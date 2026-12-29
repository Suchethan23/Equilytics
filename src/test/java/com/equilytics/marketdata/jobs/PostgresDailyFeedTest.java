package com.equilytics.marketdata.jobs;

import com.equilytics.stock.entity.Stock;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="EQ_PG_TEST_URL",matches="jdbc:postgresql:.*")
class PostgresDailyFeedTest {
    @Test void stagingAndActualCoverageAreIsolatedFromCanonicalCandles() throws Exception {
        String url=System.getenv("EQ_PG_TEST_URL");
        assertTrue(url.matches("jdbc:postgresql://(?:localhost|127\\.0\\.0\\.1):[0-9]+/equilytics_test"));
        String user=System.getenv("EQ_PG_TEST_USER"), password=System.getenv("EQ_PG_TEST_PASSWORD");
        assertNotNull(user); assertNotNull(password);
        String schema="eq_test_"+UUID.randomUUID().toString().replace("-","");
        var admin=new JdbcTemplate(new DriverManagerDataSource(url,user,password));
        try {
            Flyway.configure().dataSource(url,user,password).schemas(schema).defaultSchema(schema).load().migrate();
            var jdbc=new JdbcTemplate(new DriverManagerDataSource(url+"?currentSchema="+schema,user,password));
            var tx=new TransactionTemplate(new DataSourceTransactionManager(jdbc.getDataSource()));
            String script=Files.readString(Path.of("scripts/stage-daily-feed.sql"));
            var date=LocalDate.of(2000,1,3);
            long id=jdbc.queryForObject("INSERT INTO stocks(symbol,company_name,exchange,isin,symbol_token,created_at) VALUES ('TEST','Test','NSE','INE000A01001','123',now()) RETURNING id",Long.class);
            jdbc.update("INSERT INTO stocks(symbol,company_name,exchange,symbol_token,created_at) VALUES ('SECOND','Second','NSE','456',now())");
            jdbc.update("INSERT INTO candles(stock_id,candle_interval,candle_time,open_price,high_price,low_price,close_price,volume) VALUES (?,'ONE_DAY','2000-01-03 00:00:00+05:30',10,11,9,10,1)",id);
            var coverage=new DailyDataCoverage(jdbc);
            assertEquals(2,coverage.status(Stock.Exchange.NSE,date).eligible());
            assertEquals(1,coverage.status(Stock.Exchange.NSE,date).withAnyDailyHistory());
            assertEquals(1L,coverage.status(Stock.Exchange.NSE,date).withTargetCandle());
            assertEquals(1L,coverage.status(Stock.Exchange.NSE,date).missingTargetCandle());
            assertNull(coverage.status(Stock.Exchange.NSE,null).withTargetCandle());
            assertThrows(DataAccessException.class,()->stage(jdbc,tx,script,"a",date,date,11));
            jdbc.update("INSERT INTO exchange_sessions VALUES ('NSE',?,'2000-01-03 16:00:00+05:30')",date);
            jdbc.update("INSERT INTO exchange_calendar_days VALUES ('NSE',?,true,'2000-01-03 16:00:00+05:30','synthetic fixture',now())",date);
            stage(jdbc,tx,script,"a",date,date,11);
            assertEquals(1,coverage.recentStaging().size());
            assertEquals(1,coverage.recentStaging().getFirst().candidateMatches());
            assertThrows(DataAccessException.class,()->stage(jdbc,tx,script,"a",date,date,11));
            assertThrows(DataAccessException.class,()->stage(jdbc,tx,script,"b",date,date,8));
            assertThrows(DataAccessException.class,()->stage(jdbc,tx,script,"c",date,date.plusDays(1),11));
            assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM daily_feed_batches",Integer.class));
            assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM daily_feed_rows",Integer.class));
            assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM candles",Integer.class));
            assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM market_data_jobs",Integer.class));
            long duplicate=jdbc.queryForObject("INSERT INTO stocks(symbol,company_name,exchange,symbol_token,created_at) VALUES ('DUP','Duplicate','NSE','123',now()) RETURNING id",Long.class);
            var entity=new Stock("TEST","Test",Stock.Exchange.NSE,null,null);
            entity.setId(id); entity.setSymbolToken("123");
            assertTrue(new InstrumentIdentityGuard(jdbc).blocked(entity));
            assertEquals(1,coverage.status(Stock.Exchange.NSE,date).eligible());
            jdbc.update("DELETE FROM stocks WHERE id=?",duplicate);
            long run=jdbc.queryForObject("INSERT INTO instrument_master_runs(exchange,snapshot_sha256,created,updated,skipped,failed) VALUES ('NSE',?,0,0,0,1) RETURNING id",Long.class,"d".repeat(64));
            jdbc.update("INSERT INTO instrument_master_reviews(run_id,stock_id,symbol,reason) VALUES (?,?,'TEST','ABSENT_FROM_SNAPSHOT')",run,id);
            assertEquals(0,coverage.recentStaging().getFirst().candidateMatches());
            assertEquals(0L,coverage.status(Stock.Exchange.NSE,date).withTargetCandle());
        } finally { admin.execute("DROP SCHEMA IF EXISTS "+schema+" CASCADE"); }
    }
    private static void stage(JdbcTemplate jdbc,TransactionTemplate tx,String script,String hash,LocalDate manifestDate,LocalDate rowDate,int high) {
        tx.executeWithoutResult(status->{
            jdbc.execute("CREATE TEMP TABLE daily_feed_manifest(exchange text,session_date date,file_sha256 text,source_reference text,authorization_reference text) ON COMMIT DROP");
            jdbc.execute("CREATE TEMP TABLE daily_feed_import(session_date date,symbol text,series text,isin text,open_price numeric,high_price numeric,low_price numeric,close_price numeric,volume bigint) ON COMMIT DROP");
            jdbc.update("INSERT INTO daily_feed_manifest VALUES ('NSE',?,?,'synthetic fixture','synthetic fixture')",manifestDate,hash.repeat(64));
            jdbc.update("INSERT INTO daily_feed_import VALUES (?,'TEST','EQ','INE000A01001',10,?,9,10,1)",rowDate,high);
            jdbc.execute(script);
        });
    }
}
