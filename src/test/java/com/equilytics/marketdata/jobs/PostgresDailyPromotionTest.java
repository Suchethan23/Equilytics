package com.equilytics.marketdata.jobs;

import com.equilytics.common.exception.ConfirmedCandleConflictException;
import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.marketdata.repository.JdbcCandleRepository;
import com.equilytics.stock.entity.Stock;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="EQ_PG_TEST_URL",matches="jdbc:postgresql:.*")
class PostgresDailyPromotionTest {
    @Test void promotionIsAtomicAndConfirmedCandlesAreProtected() throws Exception {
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
            String script=Files.readString(Path.of("scripts/promote-verified-daily-feed.sql"));
            LocalDate date=LocalDate.of(2000,1,3);
            long first=jdbc.queryForObject("INSERT INTO stocks(symbol,company_name,exchange,isin,symbol_token,created_at) VALUES ('FIRST','First','NSE','INE000A01001','123',now()) RETURNING id",Long.class);
            long second=jdbc.queryForObject("INSERT INTO stocks(symbol,company_name,exchange,symbol_token,created_at) VALUES ('SECOND','Second','NSE','456',now()) RETURNING id",Long.class);
            long batch=jdbc.queryForObject("INSERT INTO daily_feed_batches(exchange,session_date,file_sha256,source_reference,authorization_reference,row_count) VALUES ('NSE',?,?,'synthetic source','synthetic authorization',2) RETURNING id",Long.class,date,"a".repeat(64));
            jdbc.update("INSERT INTO daily_feed_rows VALUES (?,'FIRST','EQ','INE000A01001',10,11,9,10,1),(?,'SECOND','EQ','INE000A01002',20,21,19,20,2)",batch,batch);
            jdbc.update("INSERT INTO candles(stock_id,candle_interval,candle_time,open_price,high_price,low_price,close_price,volume) VALUES (?,'ONE_DAY','2000-01-03 00:00:00+05:30',10,11,9,10,1)",first);
            assertThrows(DataAccessException.class,()->promote(jdbc,tx,script,batch,first,second,true,"456"));
            jdbc.update("INSERT INTO exchange_sessions VALUES ('NSE',?,'2000-01-03 16:00:00+05:30')",date);
            jdbc.update("INSERT INTO exchange_calendar_days VALUES ('NSE',?,true,'2000-01-03 16:00:00+05:30','synthetic fixture',now()-interval '31 days')",date);
            assertThrows(DataAccessException.class,()->promote(jdbc,tx,script,batch,first,second,true,"456"));
            jdbc.update("UPDATE exchange_calendar_days SET verified_at=now()");
            assertThrows(DataAccessException.class,()->promote(jdbc,tx,script,batch,first,second,false,"456"));
            assertThrows(DataAccessException.class,()->promote(jdbc,tx,script,batch,first,second,true,"999"));
            jdbc.update("UPDATE candles SET close_price=9 WHERE stock_id=?",first);
            assertThrows(DataAccessException.class,()->promote(jdbc,tx,script,batch,first,second,true,"456"));
            assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM candles",Integer.class));
            assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM daily_feed_promotions",Integer.class));
            jdbc.update("UPDATE candles SET close_price=10 WHERE stock_id=?",first);
            long run=jdbc.queryForObject("INSERT INTO instrument_master_runs(exchange,snapshot_sha256,created,updated,skipped,failed) VALUES ('NSE',?,0,0,0,1) RETURNING id",Long.class,"b".repeat(64));
            jdbc.update("INSERT INTO instrument_master_reviews(run_id,stock_id,symbol,reason) VALUES (?,?,'SECOND','ABSENT_FROM_SNAPSHOT')",run,second);
            assertThrows(DataAccessException.class,()->promote(jdbc,tx,script,batch,first,second,true,"456"));
            jdbc.update("INSERT INTO instrument_master_runs(exchange,snapshot_sha256,created,updated,skipped,failed) VALUES ('NSE',?,0,0,2,0)","c".repeat(64));
            promote(jdbc,tx,script,batch,first,second,true,"456");
            assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM candles",Integer.class));
            assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM daily_candle_confirmations",Integer.class));
            assertEquals(1,jdbc.queryForObject("SELECT inserted_count FROM daily_feed_promotions",Integer.class));
            assertEquals(1,jdbc.queryForObject("SELECT matched_count FROM daily_feed_promotions",Integer.class));
            assertNull(jdbc.queryForObject("SELECT isin FROM stocks WHERE id=?",String.class,second));
            var coverage=new DailyDataCoverage(jdbc);
            assertEquals(2L,coverage.finality(Stock.Exchange.NSE,date).confirmedTargetCandles());
            assertNull(coverage.finality(Stock.Exchange.NSE,null).confirmedTargetCandles());
            assertEquals(1,coverage.recentPromotions().size());
            assertThrows(DataAccessException.class,()->promote(jdbc,tx,script,batch,first,second,true,"456"));
            assertThrows(DataAccessException.class,()->jdbc.update("UPDATE candles SET close_price=9 WHERE stock_id=?",first));
            assertThrows(DataAccessException.class,()->jdbc.update("DELETE FROM candles WHERE stock_id=?",first));
            assertThrows(DataAccessException.class,()->jdbc.update("INSERT INTO candles(stock_id,candle_interval,candle_time,open_price,high_price,low_price,close_price,volume) VALUES (?,'ONE_DAY','2000-01-03 09:15:00+05:30',10,11,9,10,1)",first));
            var repo=new JdbcCandleRepository(jdbc);
            Instant timestamp=date.atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant();
            var same=new Candle(first,CandleInterval.ONE_DAY,timestamp,BigDecimal.TEN,BigDecimal.valueOf(11),BigDecimal.valueOf(9),BigDecimal.TEN,1L);
            tx.executeWithoutResult(t->repo.saveAll(List.of(same)));
            var changed=new Candle(first,CandleInterval.ONE_DAY,timestamp,BigDecimal.TEN,BigDecimal.valueOf(11),BigDecimal.valueOf(9),BigDecimal.valueOf(9),1L);
            var other=new Candle(first,CandleInterval.ONE_DAY,timestamp.plus(Duration.ofDays(1)),BigDecimal.TEN,BigDecimal.valueOf(11),BigDecimal.valueOf(9),BigDecimal.TEN,1L);
            assertThrows(ConfirmedCandleConflictException.class,()->tx.executeWithoutResult(t->repo.saveAll(List.of(other,changed))));
            assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM candles",Integer.class));
            assertEquals(0,BigDecimal.TEN.compareTo(jdbc.queryForObject("SELECT close_price FROM candles WHERE stock_id=?",BigDecimal.class,first)));
            tx.executeWithoutResult(t->repo.saveAll(List.of(other)));
            assertEquals(3,jdbc.queryForObject("SELECT count(*) FROM candles",Integer.class));
            assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM market_data_jobs",Integer.class));
        } finally { admin.execute("DROP SCHEMA IF EXISTS "+schema+" CASCADE"); }
    }
    private static void promote(JdbcTemplate jdbc,TransactionTemplate tx,String script,long batch,long first,long second,boolean both,String secondToken) {
        tx.executeWithoutResult(t->{
            jdbc.execute("CREATE TEMP TABLE daily_promotion_manifest(batch_id bigint NOT NULL,finality_reference text NOT NULL,reviewer_reference text NOT NULL) ON COMMIT DROP");
            jdbc.execute("CREATE TEMP TABLE daily_promotion_mapping(stock_id bigint NOT NULL,symbol text NOT NULL,series text NOT NULL,isin text NOT NULL,provider_token text NOT NULL,identity_reference text NOT NULL,PRIMARY KEY(symbol,series),UNIQUE(stock_id)) ON COMMIT DROP");
            jdbc.update("INSERT INTO daily_promotion_manifest VALUES (?,'synthetic finality','synthetic reviewer')",batch);
            jdbc.update("INSERT INTO daily_promotion_mapping VALUES (?,'FIRST','EQ','INE000A01001','123','synthetic identity')",first);
            if(both) jdbc.update("INSERT INTO daily_promotion_mapping VALUES (?,'SECOND','EQ','INE000A01002',?,'synthetic identity')",second,secondToken);
            jdbc.execute(script);
        });
    }
}
