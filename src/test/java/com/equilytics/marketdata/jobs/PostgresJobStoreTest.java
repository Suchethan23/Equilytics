package com.equilytics.marketdata.jobs;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.time.*;
import java.util.UUID;
import java.util.List;
import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.equilytics.marketdata.entity.CandleInterval.ONE_DAY;

/** Explicit opt-in against a dedicated disposable PostgreSQL database; isolated random schema. */
@EnabledIfEnvironmentVariable(named="EQ_PG_TEST_URL",matches="jdbc:postgresql:.*")
class PostgresJobStoreTest {
    @Test void migrationDedupRecoveryAndCompletion() throws Exception {
        String url=System.getenv("EQ_PG_TEST_URL");
        assertTrue(url.matches("jdbc:postgresql://(?:localhost|127\\.0\\.0\\.1):[0-9]+/equilytics_test"),"Use a dedicated local equilytics_test database");
        String user=System.getenv("EQ_PG_TEST_USER"), password=System.getenv("EQ_PG_TEST_PASSWORD");
        assertNotNull(user); assertNotNull(password);
        String schema="eq_test_"+UUID.randomUUID().toString().replace("-","");
        var admin=new JdbcTemplate(new DriverManagerDataSource(url,user,password));
        try {
            Flyway.configure().dataSource(url,user,password).schemas(schema).defaultSchema(schema).load().migrate();
            var jdbc=new JdbcTemplate(new DriverManagerDataSource(url+"?currentSchema="+schema,user,password));
            long stock=jdbc.queryForObject("INSERT INTO stocks(symbol,company_name,exchange,created_at) VALUES ('TEST','Test','NSE',now()) RETURNING id",Long.class);
            var budget=new com.equilytics.smartapi.http.HistoricalRequestBudget(jdbc,Clock.fixed(Instant.parse("2026-12-28T14:00:00Z"),ZoneOffset.UTC),2,true);
            var accepted=concurrent(8,()->{try { budget.reserve(); return true; } catch(com.equilytics.smartapi.http.HistoricalRequestBudget.Exhausted e) { return false; }});
            assertEquals(2,accepted.stream().filter(Boolean::booleanValue).count());
            assertFalse(budget.available());
            assertThrows(com.equilytics.smartapi.http.HistoricalRequestBudget.Exhausted.class,budget::reserve);
            assertEquals(2,budget.used());
            var store = new JobStore(jdbc);

            Instant to = Instant.parse("2026-12-27T14:00:00Z");
            Instant from = to.minus(Duration.ofDays(1));

            LocalDate date = LocalDate.of(2026, 12, 27);            var ids=concurrent(8,()->store.enqueue(stock,ONE_DAY,"HISTORY",date,from,to).orElseThrow().id());
            assertEquals(1,Set.copyOf(ids).size());
            var first=store.find(ids.getFirst()).orElseThrow();
            assertEquals(first.id(),store.enqueue(stock,ONE_DAY,"HISTORY",date,from,to).orElseThrow().id());
            assertEquals(first.id(),store.enqueue(stock,ONE_DAY,"DAILY",date,from,to).orElseThrow().id());
            var claims=concurrent(8,store::claim);
            assertEquals(1,claims.stream().filter(java.util.Optional::isPresent).count());
            var interrupted=claims.stream().flatMap(java.util.Optional::stream).findFirst().orElseThrow();
            assertEquals(1,interrupted.attempts());
            store.recover(); var second=store.claim().orElseThrow(); assertEquals(2,second.attempts());
            store.finish(interrupted,"COMPLETED",99,null,to);
            assertEquals("RUNNING",store.find(first.id()).orElseThrow().status());
            store.finish(second,"COMPLETED",1,null,to);
            assertEquals("COMPLETED",store.find(first.id()).orElseThrow().status());
            assertEquals(first.id(),store.enqueue(stock,ONE_DAY,"HISTORY",date,from,to).orElseThrow().id());
            var daily=store.enqueue(stock,ONE_DAY,"DAILY",date,from,to).orElseThrow();
            assertNotEquals(first.id(),daily.id());
            var running=store.claim().orElseThrow();
            store.deferForBudget(running,Instant.now().plusSeconds(3600));
            assertEquals(0,store.find(daily.id()).orElseThrow().attempts());
            assertTrue(store.claim().isEmpty());
            // Retire the simulated deferred job so the freshness request can create its own target.
            jdbc.update("UPDATE market_data_jobs SET status='SUPERSEDED' WHERE id=?",daily.id());
            assertEquals(5,jdbc.queryForObject("SELECT count(*) FROM flyway_schema_history WHERE success AND version IS NOT NULL",Integer.class));
            // Exercise real JDBC upsert, daily freshness and lifecycle guard in the same isolated schema.
            var repo=new com.equilytics.marketdata.repository.JdbcCandleRepository(jdbc);
            var memory=new com.equilytics.stock.repository.InMemoryStockRepository();
            var stockEntity=new com.equilytics.stock.entity.Stock("TEST","Test",com.equilytics.stock.entity.Stock.Exchange.NSE,null,null);
            stockEntity.setId(stock);stockEntity.setSymbolToken("123");memory.save(stockEntity);
            var service=new com.equilytics.stock.service.StockService(memory);
            var fixed=Clock.fixed(Instant.parse("2026-12-28T14:00:00Z"),ZoneOffset.UTC);
            var engine=new MarketDataEngine(jdbc,service,null,fixed,false,Set.of(stockEntity.getExchange()),budget);
            assertEquals("NO_DATA",engine.freshness(stock,ONE_DAY).state());
            var zone=ZoneId.of("Asia/Kolkata"); var session=LocalDate.of(2026,12,28);
            var stamp=session.atStartOfDay(zone).toInstant();
            var price=java.math.BigDecimal.valueOf(100);
            var oldBar=new com.equilytics.marketdata.entity.Candle(stock,ONE_DAY,stamp.minus(Duration.ofDays(4)),price,price,price,price,1);
            repo.saveAll(List.of(oldBar));
            assertEquals("CALENDAR_UNKNOWN",engine.freshness(stock,ONE_DAY).state());
            jdbc.update("INSERT INTO exchange_sessions VALUES ('NSE',?,?)",session,JobStore.utc(session.atTime(15,30).atZone(zone).toInstant()));
            assertEquals("STALE",engine.freshness(stock,ONE_DAY).state());
            var staleJob=engine.ensure(stock,ONE_DAY).job();
            assertNotNull(staleJob); assertEquals("DAILY",staleJob.kind());
            assertEquals(session,staleJob.requestDate());
            assertEquals(staleJob.id(),engine.ensure(stock,ONE_DAY).job().id());
            var newBar=new com.equilytics.marketdata.entity.Candle(stock,ONE_DAY,stamp,price,price,price,price,2);
            repo.saveAll(List.of(newBar,newBar));
            assertEquals(2,repo.count(stock,ONE_DAY));
            assertEquals("SESSION_UNCONFIRMED",engine.freshness(stock,ONE_DAY).state());
            var confirmation=store.claim().orElseThrow();
            assertEquals(staleJob.id(),confirmation.id());
            store.finish(confirmation,"COMPLETED",1,null,Instant.now());
            assertEquals("LIMITED_HISTORY",engine.freshness(stock,ONE_DAY).state());
            assertNull(engine.ensure(stock,ONE_DAY).job());
            long run=jdbc.queryForObject("INSERT INTO instrument_master_runs(exchange,snapshot_sha256,created,updated,skipped,failed) VALUES ('NSE',?,0,0,0,1) RETURNING id",Long.class,"a".repeat(64));
            jdbc.update("INSERT INTO instrument_master_reviews(run_id,stock_id,symbol,observed_token,reason) VALUES (?,?, 'TEST','999','TOKEN_CHANGED')",run,stock);
            assertFalse(engine.freshness(stock,ONE_DAY).eligible());
            assertThrows(org.springframework.web.server.ResponseStatusException.class,()->new InstrumentIdentityGuard(jdbc).requireVerified(stockEntity));
        } finally { admin.execute("DROP SCHEMA IF EXISTS "+schema+" CASCADE"); }
    }
    private static <T> List<T> concurrent(int n,Callable<T> task) throws Exception {
        try(var executor=Executors.newFixedThreadPool(n)) {
            var gate=new CyclicBarrier(n);
            List<Future<T>> futures=new ArrayList<>();
            for(int i=0;i<n;i++) futures.add(executor.submit(()->{gate.await(10,TimeUnit.SECONDS);return task.call();}));
            List<T> results=new ArrayList<>();
            for(var future:futures) results.add(future.get(30,TimeUnit.SECONDS));
            return results;
        }
    }
}
