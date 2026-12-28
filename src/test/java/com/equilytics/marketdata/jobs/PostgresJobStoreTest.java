package com.equilytics.marketdata.jobs;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.time.*;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static com.equilytics.marketdata.entity.CandleInterval.ONE_DAY;

/** Explicit opt-in against a dedicated disposable PostgreSQL database; isolated random schema. */
@EnabledIfEnvironmentVariable(named="EQ_PG_TEST_URL",matches="jdbc:postgresql:.*")
class PostgresJobStoreTest {
    @Test void migrationDedupRecoveryAndCompletion() {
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
            var budget=new com.equilytics.smartapi.http.HistoricalRequestBudget(jdbc,Clock.systemUTC(),2,true);
            budget.reserve(); budget.reserve();
            assertFalse(budget.available());
            assertThrows(com.equilytics.smartapi.http.HistoricalRequestBudget.Exhausted.class,budget::reserve);
            assertEquals(2,budget.used());
            var store=new JobStore(jdbc); Instant to=Instant.now(),from=to.minus(Duration.ofDays(1)); LocalDate date=LocalDate.now();
            var first=store.enqueue(stock,ONE_DAY,"HISTORY",date,from,to).orElseThrow();
            assertEquals(first.id(),store.enqueue(stock,ONE_DAY,"HISTORY",date,from,to).orElseThrow().id());
            assertEquals(first.id(),store.enqueue(stock,ONE_DAY,"DAILY",date,from,to).orElseThrow().id());
            assertEquals(1,store.claim().orElseThrow().attempts());
            store.recover(); var second=store.claim().orElseThrow(); assertEquals(2,second.attempts());
            store.finish(second,"COMPLETED",1,null,to);
            assertEquals("COMPLETED",store.find(first.id()).orElseThrow().status());
            assertEquals(first.id(),store.enqueue(stock,ONE_DAY,"HISTORY",date,from,to).orElseThrow().id());
            assertNotEquals(first.id(),store.enqueue(stock,ONE_DAY,"DAILY",date,from,to).orElseThrow().id());
        } finally { admin.execute("DROP SCHEMA IF EXISTS "+schema+" CASCADE"); }
    }
}
