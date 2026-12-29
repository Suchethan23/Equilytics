package com.equilytics.account;

import com.equilytics.common.security.LocalApiGuard;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import java.util.UUID;
import java.util.regex.Pattern;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.springframework.test.annotation.DirtiesContext;

/** Full MVC filter chain, actual password login and V1-V11 on isolated PostgreSQL. */
@SpringBootTest(properties={"spring.flyway.enabled=true","spring.jpa.hibernate.ddl-auto=validate","equilytics.accounts.shared-market-data=true","equilytics.accounts.registration-enabled=false"})
@ActiveProfiles("test")
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@EnabledIfEnvironmentVariable(named="EQ_PG_TEST_URL",matches="jdbc:postgresql:.*")
class PostgresWorkspaceSecurityTest {
    private static final String SCHEMA="eq_test_"+UUID.randomUUID().toString().replace("-","");
    private static final String PASSWORD="synthetic-password-123";
    @DynamicPropertySource static void db(DynamicPropertyRegistry registry) {
        String url=System.getenv("EQ_PG_TEST_URL");
        if(url==null || !url.matches("jdbc:postgresql://(?:localhost|127\\.0\\.0\\.1):[0-9]+/equilytics_test")) throw new IllegalStateException("Dedicated test database required");
        registry.add("spring.datasource.url",()->url+"?currentSchema="+SCHEMA);
        registry.add("spring.datasource.username",()->System.getenv("EQ_PG_TEST_USER"));
        registry.add("spring.datasource.password",()->System.getenv("EQ_PG_TEST_PASSWORD"));
        registry.add("spring.flyway.schemas",()->SCHEMA);registry.add("spring.flyway.default-schema",()->SCHEMA);
    }
    @Autowired WebApplicationContext context;
    @Autowired LocalApiGuard guard;
    @Autowired AccountService accounts;
    @Autowired WorkspaceService workspace;
    @Autowired com.equilytics.stock.repository.StockRepository testStocks;
    @Autowired JdbcTemplate jdbc;
    @Autowired javax.sql.DataSource dataSource;
    @Autowired org.springframework.security.crypto.password.PasswordEncoder encoder;
    private MockMvc mvc;
    @AfterAll static void cleanup() {
        String url=System.getenv("EQ_PG_TEST_URL");
        if(url==null || !url.matches("jdbc:postgresql://(?:localhost|127\\.0\\.0\\.1):[0-9]+/equilytics_test")) return;
        var db=new JdbcTemplate(new DriverManagerDataSource(url,System.getenv("EQ_PG_TEST_USER"),System.getenv("EQ_PG_TEST_PASSWORD")));
        db.execute("DROP SCHEMA IF EXISTS "+SCHEMA+" CASCADE");
    }
    private String csrf(MockHttpSession session) throws Exception {
        String body=mvc.perform(get("/api/auth/csrf").session(session).header("Host","localhost:8080")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var match=Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"").matcher(body);assertTrue(match.find());return match.group(1);
    }
    private MockHttpSession login(String email, String password) throws Exception {
        var session = new MockHttpSession();

        String token = csrf(session);
        String oldSessionId = session.getId();

        var result = mvc.perform(
                        post("/api/auth/login")
                                .session(session)
                                .with(request -> {
                                    request.setRequestedSessionId(oldSessionId);
                                    request.setRequestedSessionIdValid(true);
                                    request.setRequestedSessionIdFromCookie(true);
                                    return request;
                                })
                                .header("Host", "localhost:8080")
                                .header("X-CSRF-TOKEN", token)
                                .param("email", email)
                                .param("password", password)
                )
                .andExpect(status().isNoContent())
                .andReturn();

        var authenticated =
                (MockHttpSession) result.getRequest().getSession(false);

        assertNotNull(authenticated);

        assertNotEquals(
                oldSessionId,
                authenticated.getId(),
                "Session ID must rotate after successful authentication"
        );

        return authenticated;
    }
    private void confirmedFixture(long stock,java.time.LocalDate day,double price) {
        var close=day.atTime(16,0).atOffset(java.time.ZoneOffset.ofHoursMinutes(5,30));
        jdbc.update("INSERT INTO exchange_sessions(exchange,session_date,closes_at) VALUES ('NSE',?,?)",day,close);
        jdbc.update("""
            INSERT INTO exchange_calendar_days(exchange,session_date,trading_day,closes_at,source_reference,verified_at)
            VALUES ('NSE',?,TRUE,?,'synthetic test',now()-interval '1 minute')
            ON CONFLICT(exchange,session_date) DO UPDATE SET trading_day=TRUE,closes_at=excluded.closes_at
            """,day,close);
        long candle=jdbc.queryForObject("""
            INSERT INTO candles(stock_id,candle_interval,candle_time,open_price,high_price,low_price,close_price,volume)
            VALUES (?,'ONE_DAY',?,?,?,?,?,1000) RETURNING id
            """,Long.class,stock,day.atStartOfDay().atOffset(java.time.ZoneOffset.ofHoursMinutes(5,30)),price,price+1,price-1,price);
        long batch=jdbc.queryForObject("""
            INSERT INTO daily_feed_batches(exchange,session_date,file_sha256,source_reference,authorization_reference,row_count)
            VALUES ('NSE',?,repeat('a',64),'synthetic test','synthetic test',1) RETURNING id
            """,Long.class,day);
        jdbc.update("""
            INSERT INTO daily_feed_rows(batch_id,symbol,series,isin,open_price,high_price,low_price,close_price,volume)
            VALUES (?,'TEST','EQ','INE144J01027',?,?,?,?,1000)
            """,batch,price,price+1,price-1,price);
        jdbc.update("INSERT INTO daily_feed_promotions(batch_id,finality_reference,reviewer_reference,inserted_count,matched_count) VALUES (?,'synthetic test','synthetic test',1,0)",batch);
        jdbc.update("""
            INSERT INTO daily_candle_confirmations(candle_id,batch_id,stock_id,exchange,session_date,symbol,series,isin,provider_token,identity_reference)
            VALUES (?,?,?,'NSE',?,'TEST','EQ','INE144J01027','123','synthetic test')
            """,candle,batch,stock,day);
    }
    @Test void realSessionsOwnershipCsrfAndRevocation() throws Exception {
        mvc=MockMvcBuilders.webAppContextSetup(context).addFilters(guard).apply(springSecurity()).build();
        accounts.bootstrap("admin@example.test","Admin",PASSWORD);
        assertThrows(IllegalStateException.class,()->accounts.bootstrap("second@example.test","Second",PASSWORD));
        var a=accounts.createUser(null,"alice@example.test","Alice",PASSWORD);
        var b=accounts.createUser(null,"bob@example.test","Bob",PASSWORD);
        long stock=jdbc.queryForObject("INSERT INTO stocks(symbol,company_name,exchange,created_at) VALUES ('TEST','Synthetic','NSE',now()) RETURNING id",Long.class);
        // The test profile uses an in-memory stock repository; mirror the JDBC FK fixture.
        var fixture=new com.equilytics.stock.entity.Stock("TEST","Synthetic",com.equilytics.stock.entity.Stock.Exchange.NSE,null,null);
        fixture.setId(stock);testStocks.save(fixture);
        long listA=workspace.lists(a.id()).getFirst().id(),listB=workspace.lists(b.id()).getFirst().id();
        assertNotEquals(listA,listB);
        assertNotEquals(PASSWORD,jdbc.queryForObject("SELECT password_hash FROM app_users WHERE id=?",String.class,a.id()));
        mvc.perform(get("/api/stocks").header("Host","localhost:8080")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").header("Host","localhost:8080").param("email",a.email()).param("password",PASSWORD)).andExpect(status().isForbidden());
        var anonymous=new MockHttpSession();
        mvc.perform(post("/api/auth/register").session(anonymous).header("Host","localhost:8080").header("X-CSRF-TOKEN",csrf(anonymous)).contentType("application/json").content("{\"email\":\"new@example.test\",\"displayName\":\"New\",\"password\":\"synthetic-password-123\"}")).andExpect(status().isForbidden());
        var alice=login(a.email(),PASSWORD);var bob=login(b.email(),PASSWORD);var admin=login("admin@example.test",PASSWORD);
        mvc.perform(get("/api/auth/session").session(alice).header("Host","localhost:8080")).andExpect(status().isOk()).andExpect(jsonPath("$.user.id").value(a.id())).andExpect(jsonPath("$.user.passwordHash").doesNotExist());
        mvc.perform(get("/api/stocks").session(alice).header("Host","localhost:8080")).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(stock));
        mvc.perform(get("/api/stocks/"+stock+"/advanced-analysis").header("Host","localhost:8080")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/stocks/"+stock+"/advanced-analysis").session(alice).header("Host","localhost:8080")).andExpect(status().isOk()).andExpect(jsonPath("$.points").isEmpty());
        mvc.perform(get("/api/stocks/"+stock+"/advanced-analysis?limit=1001").session(alice).header("Host","localhost:8080")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/market-data/live/"+stock).session(alice).header("Host","localhost:8080")).andExpect(status().isForbidden());
        mvc.perform(get("/api/market-data/live/"+stock).session(admin).header("Host","localhost:8080")).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("DISABLED")).andExpect(jsonPath("$.bars").isEmpty());
        mvc.perform(get("/api/stocks/"+stock+"/quote").session(alice).header("Host","localhost:8080")).andExpect(status().isForbidden());
        mvc.perform(post("/api/instruments/import").session(alice).header("Host","localhost:8080").header("X-CSRF-TOKEN",csrf(alice))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/users").session(alice).header("Host","localhost:8080")).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/users").session(admin).header("Host","localhost:8080")).andExpect(status().isOk());
        mvc.perform(put("/api/me/watchlists/"+listA+"/stocks/"+stock).session(alice).header("Host","localhost:8080")).andExpect(status().isForbidden());
        mvc.perform(put("/api/me/watchlists/"+listA+"/stocks/"+stock).session(alice).header("Host","localhost:8080").header("X-CSRF-TOKEN",csrf(alice))).andExpect(status().isNoContent());
        mvc.perform(delete("/api/me/watchlists/"+listA+"/stocks/"+stock).session(bob).header("Host","localhost:8080").header("X-CSRF-TOKEN",csrf(bob))).andExpect(status().isNotFound());
        mvc.perform(get("/api/me/watchlists").session(bob).header("Host","localhost:8080")).andExpect(status().isOk()).andExpect(jsonPath("$[0].stockIds").isEmpty());
        assertEquals(java.util.List.of(stock),workspace.lists(a.id()).getFirst().stockIds());
        mvc.perform(get("/api/me/preferences").session(bob).header("Host","localhost:8080").header("X-Equilytics-User",Long.toString(a.id()))).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/me/profile").session(alice).header("Host","localhost:8080").header("Origin","https://foreign.example").header("X-CSRF-TOKEN",csrf(alice)).contentType("application/json").content("{\"name\":\"Other\"}")).andExpect(status().isForbidden());
        var extra=workspace.create(a.id(),"Research");
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->workspace.rename(b.id(),extra.id(),"Wrong"));
        workspace.rename(a.id(),extra.id(),"Research renamed");
        assertEquals("Research renamed",workspace.lists(a.id()).getLast().name());
        workspace.delete(a.id(),extra.id());
        assertEquals(1,workspace.lists(a.id()).size());
        mvc.perform(put("/api/me/preferences").session(alice).header("Host","localhost:8080").header("X-CSRF-TOKEN",csrf(alice)).contentType("application/json").content("{\"defaultExchange\":\"NSE\",\"defaultInterval\":\"FIVE_MINUTE\",\"indicators\":{\"smaPeriod\":25,\"emaPeriod\":20,\"rsiPeriod\":14,\"macdFast\":12,\"macdSlow\":26,\"macdSignal\":9,\"supertrendAtrPeriod\":10,\"supertrendFactor\":3}}")).andExpect(status().isOk());
        assertEquals("NSE",workspace.preferences(a.id()).defaultExchange());
        assertEquals("ALL",workspace.preferences(b.id()).defaultExchange());
        assertEquals(25,workspace.preferences(a.id()).indicators().smaPeriod());
        // Strategy endpoints use the actual PostgreSQL tables and session ownership.
        String draft="{\"name\":\"Test rule\",\"stockId\":"+stock+",\"interval\":\"ONE_DAY\",\"config\":{\"rule\":\"EMA_RSI\",\"emaPeriod\":20,\"rsiFloor\":50,\"dailyGate\":false,\"costBps\":10}}";
        mvc.perform(get("/api/me/strategies").header("Host","localhost:8080")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/me/strategies").session(alice).header("Host","localhost:8080").contentType("application/json").content(draft)).andExpect(status().isForbidden());
        mvc.perform(post("/api/me/strategies").session(alice).header("Host","localhost:8080").header("X-CSRF-TOKEN",csrf(alice)).contentType("application/json").content(draft)).andExpect(status().isCreated());
        long strategy=jdbc.queryForObject("SELECT id FROM user_strategies WHERE user_id=?",Long.class,a.id());
        mvc.perform(get("/api/me/strategies").session(bob).header("Host","localhost:8080")).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/me/strategies/"+strategy+"/backtest").session(bob).header("Host","localhost:8080")).andExpect(status().isNotFound());
        mvc.perform(delete("/api/me/strategies/"+strategy).session(bob).header("Host","localhost:8080").header("X-CSRF-TOKEN",csrf(bob))).andExpect(status().isNotFound());
        mvc.perform(get("/api/me/strategies/"+strategy+"/backtest?limit=49").session(alice).header("Host","localhost:8080")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/me/strategies/"+strategy+"/backtest").session(alice).header("Host","localhost:8080")).andExpect(status().isOk()).andExpect(jsonPath("$.result.observations").value(0));
        jdbc.update("""
            INSERT INTO candles(stock_id,candle_interval,candle_time,open_price,high_price,low_price,close_price,volume)
            SELECT ?,'ONE_DAY',((now() AT TIME ZONE 'Asia/Kolkata')::date-300+n)::timestamp AT TIME ZONE 'Asia/Kolkata',100+n,101+n,99+n,100+n,1000
            FROM generate_series(0,59) n
            """,stock);
        mvc.perform(get("/api/me/strategies/"+strategy+"/backtest?limit=50").session(alice).header("Host","localhost:8080")).andExpect(status().isOk()).andExpect(jsonPath("$.result.observations").value(50));
        mvc.perform(put("/api/me/strategies/"+strategy+"/monitor").session(alice).header("Host","localhost:8080").header("X-CSRF-TOKEN",csrf(alice)).contentType("application/json").content("{\"enabled\":true}")).andExpect(status().isOk());
        mvc.perform(post("/api/me/strategies/"+strategy+"/evaluate").session(alice).header("Host","localhost:8080").header("X-CSRF-TOKEN",csrf(alice))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("WAITING_FOR_CONFIRMED_HISTORY"));
        mvc.perform(get("/api/me/strategies/events").session(alice).header("Host","localhost:8080")).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        // Synthetic calendar only: establish a confirmed baseline, then a new session transition.
        jdbc.update("UPDATE stocks SET isin='INE144J01027',symbol_token='123' WHERE id=?",stock);
        var today=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
        for(int i=121;i>=2;i--)confirmedFixture(stock,today.minusDays(i),250-i);
        for(int i=1;i>=0;i--)jdbc.update("""
            INSERT INTO exchange_calendar_days(exchange,session_date,trading_day,source_reference,verified_at)
            VALUES ('NSE',?,FALSE,'synthetic test',now()-interval '1 minute')
            """,today.minusDays(i));
        mvc.perform(post("/api/me/strategies/"+strategy+"/evaluate").session(alice).header("Host","localhost:8080").header("X-CSRF-TOKEN",csrf(alice))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("BASELINE_ESTABLISHED")).andExpect(jsonPath("$.state").value("LONG"));
        confirmedFixture(stock,today.minusDays(1),50);
        mvc.perform(post("/api/me/strategies/"+strategy+"/evaluate").session(alice).header("Host","localhost:8080").header("X-CSRF-TOKEN",csrf(alice))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("TRANSITION_RECORDED"));
        mvc.perform(post("/api/me/strategies/"+strategy+"/evaluate").session(alice).header("Host","localhost:8080").header("X-CSRF-TOKEN",csrf(alice))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ALREADY_EVALUATED"));
        mvc.perform(get("/api/me/strategies/events").session(alice).header("Host","localhost:8080")).andExpect(status().isOk()).andExpect(jsonPath("$[0].deliveryStatus").value("LOCAL_ONLY")).andExpect(jsonPath("$[0].state").value("FLAT"));
        mvc.perform(get("/api/me/strategies/events").session(bob).header("Host","localhost:8080")).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        assertEquals(1L,jdbc.queryForObject("SELECT count(*) FROM strategy_signal_events WHERE strategy_id=?",Long.class,strategy));
        mvc.perform(delete("/api/me/strategies/"+strategy).session(alice).header("Host","localhost:8080").header("X-CSRF-TOKEN",csrf(alice))).andExpect(status().isNoContent());
        var secondAlice=login(a.email(),PASSWORD);
        mvc.perform(post("/api/me/password").session(alice).header("Host","localhost:8080").header("X-CSRF-TOKEN",csrf(alice)).contentType("application/json").content("{\"currentPassword\":\"synthetic-password-123\",\"newPassword\":\"synthetic-password-456\"}")).andExpect(status().isNoContent());
        mvc.perform(get("/api/me/watchlists").session(secondAlice).header("Host","localhost:8080")).andExpect(status().isUnauthorized());
        accounts.setEnabled(accounts.profile(jdbc.queryForObject("SELECT id FROM app_users WHERE role='ADMIN'",Long.class)).id(),b.id(),false);
        mvc.perform(get("/api/me/watchlists").session(bob).header("Host","localhost:8080")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/logout").session(admin).header("Host","localhost:8080").header("X-CSRF-TOKEN",csrf(admin))).andExpect(status().isNoContent());
        assertTrue(admin.isInvalid());

        // Offline operator recovery: same account, no HTTP reset route, atomic audit and revocation.
        var beforeReset=login("admin@example.test",PASSWORD);
        long adminId=jdbc.queryForObject("SELECT id FROM app_users WHERE role='ADMIN'",Long.class);
        long version=jdbc.queryForObject("SELECT auth_version FROM app_users WHERE id=?",Long.class,adminId);
        var adminLists=workspace.lists(adminId);
        var adminPreferences=workspace.preferences(adminId);
        String next="synthetic-admin-recovery-456";
        assertThrows(IllegalArgumentException.class,()->AdminPasswordRecovery.reset(dataSource,encoder,a.email(),next));
        assertThrows(IllegalArgumentException.class,()->AdminPasswordRecovery.reset(dataSource,encoder,"missing@example.test",next));
        assertThrows(IllegalArgumentException.class,()->AdminPasswordRecovery.reset(dataSource,encoder,"admin@example.test",PASSWORD));
        assertThrows(IllegalArgumentException.class,()->AdminPasswordRecovery.reset(dataSource,encoder,"admin@example.test","short"));
        // Force an audit failure to verify that the password/version update rolls back too.
        jdbc.execute("ALTER TABLE account_audit_events ADD CONSTRAINT reject_recovery_test CHECK (event_type <> 'ADMIN_PASSWORD_RESET')");
        try {
            assertThrows(org.springframework.dao.DataAccessException.class,()->AdminPasswordRecovery.reset(dataSource,encoder,"admin@example.test",next));
            assertEquals(version,jdbc.queryForObject("SELECT auth_version FROM app_users WHERE id=?",Long.class,adminId));
            assertTrue(encoder.matches(PASSWORD,jdbc.queryForObject("SELECT password_hash FROM app_users WHERE id=?",String.class,adminId)));
        } finally {
            jdbc.execute("ALTER TABLE account_audit_events DROP CONSTRAINT reject_recovery_test");
        }
        AdminPasswordRecovery.reset(dataSource,encoder,"admin@example.test",next);
        assertEquals(version+1,jdbc.queryForObject("SELECT auth_version FROM app_users WHERE id=?",Long.class,adminId));
        assertEquals(adminLists,workspace.lists(adminId));
        assertEquals(adminPreferences,workspace.preferences(adminId));
        assertEquals(1L,jdbc.queryForObject("SELECT COUNT(*) FROM account_audit_events WHERE subject_id=? AND actor_id IS NULL AND event_type='ADMIN_PASSWORD_RESET'",Long.class,adminId));
        mvc.perform(get("/api/me/watchlists").session(beforeReset).header("Host","localhost:8080")).andExpect(status().isUnauthorized());
        var oldLogin=new MockHttpSession();
        mvc.perform(post("/api/auth/login").session(oldLogin).header("Host","localhost:8080").header("X-CSRF-TOKEN",csrf(oldLogin)).param("email","admin@example.test").param("password",PASSWORD)).andExpect(status().isUnauthorized());
        var recovered=login("admin@example.test",next);
        mvc.perform(get("/api/auth/session").session(recovered).header("Host","localhost:8080")).andExpect(status().isOk()).andExpect(jsonPath("$.user.id").value(adminId));
    }
}
