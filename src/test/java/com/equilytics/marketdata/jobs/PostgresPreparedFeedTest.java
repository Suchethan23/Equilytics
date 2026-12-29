package com.equilytics.marketdata.jobs;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises the actual psql orchestration, not a substitute SQL implementation. Synthetic data only. */
@EnabledIfEnvironmentVariable(named="EQ_PG_TEST_URL",matches="jdbc:postgresql:.*")
class PostgresPreparedFeedTest {
    @Test void preparedFeedDryRunCommitAndDuplicateRejection() throws Exception {
        String url=System.getenv("EQ_PG_TEST_URL"),user=System.getenv("EQ_PG_TEST_USER"),password=System.getenv("EQ_PG_TEST_PASSWORD");
        assertTrue(url.matches("jdbc:postgresql://(?:localhost|127\\.0\\.0\\.1):[0-9]+/equilytics_test"));
        assertNotNull(user);assertNotNull(password);
        URI uri=URI.create(url.substring(5));
        String schema="eq_test_"+UUID.randomUUID().toString().replace("-","");
        Path dir=Files.createTempDirectory("eq-prepared-test-");
        var admin=new JdbcTemplate(new DriverManagerDataSource(url,user,password));
        try {
            Flyway.configure().dataSource(url,user,password).schemas(schema).defaultSchema(schema).load().migrate();
            var jdbc=new JdbcTemplate(new DriverManagerDataSource(url+"?currentSchema="+schema,user,password));
            long id=jdbc.queryForObject("INSERT INTO stocks(symbol,company_name,exchange,symbol_token,created_at) VALUES ('EXAMPLE','Synthetic','NSE','123',now()) RETURNING id",Long.class);
            jdbc.update("INSERT INTO exchange_sessions VALUES ('NSE','2000-01-03','2000-01-03 16:00:00+05:30')");
            jdbc.update("INSERT INTO exchange_calendar_days VALUES ('NSE','2000-01-03',true,'2000-01-03 16:00:00+05:30','synthetic',now())");
            Files.writeString(dir.resolve("manifest.csv"),"exchange,session_date,file_sha256,source_reference,authorization_reference\nNSE,2000-01-03,"+"a".repeat(64)+",synthetic source,synthetic authorization\n");
            Files.writeString(dir.resolve("normalized.csv"),"session_date,symbol,series,isin,open_price,high_price,low_price,close_price,volume\n2000-01-03,EXAMPLE,EQ,INE002A01018,10,12,9,11,123\n");
            Files.writeString(dir.resolve("mapping.csv"),"stock_id,symbol,series,isin,provider_token,identity_reference\n"+id+",EXAMPLE,EQ,INE002A01018,123,synthetic identity\n");
            Files.writeString(dir.resolve("approval.csv"),"finality_reference,reviewer_reference\nsynthetic finality,synthetic reviewer\n");
            assertEquals(0,run(dir,uri,user,password,schema,false));
            assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM daily_feed_batches",Integer.class));
            assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM candles",Integer.class));
            // Invalid identity must roll back staging too.
            Files.writeString(dir.resolve("mapping.csv"),"stock_id,symbol,series,isin,provider_token,identity_reference\n"+id+",EXAMPLE,EQ,INE002A01018,999,synthetic identity\n");
            assertNotEquals(0,run(dir,uri,user,password,schema,true));
            assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM daily_feed_batches",Integer.class));
            Files.writeString(dir.resolve("mapping.csv"),"stock_id,symbol,series,isin,provider_token,identity_reference\n"+id+",EXAMPLE,EQ,INE002A01018,123,synthetic identity\n");
            assertEquals(0,run(dir,uri,user,password,schema,true));
            assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM candles",Integer.class));
            assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM daily_candle_confirmations",Integer.class));
            assertNotEquals(0,run(dir,uri,user,password,schema,true));
            assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM daily_feed_batches",Integer.class));
        } finally {
            try {admin.execute("DROP SCHEMA IF EXISTS "+schema+" CASCADE");}
            finally {try(var walk=Files.walk(dir)){for(Path p:walk.sorted(Comparator.reverseOrder()).toList())Files.delete(p);}}
        }
    }
    @Test void reviewedReferenceAndCalendarDryRunCommitAndConflict() throws Exception {
        String url=System.getenv("EQ_PG_TEST_URL"),user=System.getenv("EQ_PG_TEST_USER"),password=System.getenv("EQ_PG_TEST_PASSWORD");
        assertTrue(url.matches("jdbc:postgresql://(?:localhost|127\\.0\\.0\\.1):[0-9]+/equilytics_test"));
        assertNotNull(user);assertNotNull(password);
        URI uri=URI.create(url.substring(5));String schema="eq_test_"+UUID.randomUUID().toString().replace("-","");
        Path dir=Files.createTempDirectory("eq-reference-pg-");var admin=new JdbcTemplate(new DriverManagerDataSource(url,user,password));
        try {
            Flyway.configure().dataSource(url,user,password).schemas(schema).defaultSchema(schema).load().migrate();
            var jdbc=new JdbcTemplate(new DriverManagerDataSource(url+"?currentSchema="+schema,user,password));
            long id=jdbc.queryForObject("INSERT INTO stocks(symbol,company_name,exchange,symbol_token,created_at) VALUES ('EXAMPLE','EXAMPLE','NSE','123',now()) RETURNING id",Long.class);
            Files.writeString(dir.resolve("candidates.csv"),"session_date,stock_id,symbol,series,isin,provider_token,company_name,listing_date,current_isin,current_company_name\n2000-01-03,"+id+",EXAMPLE,EQ,INE002A01018,123,Example Company,1999-01-01,,EXAMPLE\n");
            Files.writeString(dir.resolve("reviewed-mapping.csv"),"session_date,stock_id,symbol,series,isin,provider_token,identity_reference\n2000-01-03,"+id+",EXAMPLE,EQ,INE002A01018,123,synthetic evidence\n");
            assertEquals(0,run(dir,uri,user,password,schema,false,"enrich-reviewed-nse.sql"));
            assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM instrument_reference_enrichments",Integer.class));
            assertNull(jdbc.queryForObject("SELECT isin FROM stocks WHERE id=?",String.class,id));
            jdbc.update("UPDATE stocks SET symbol_token='999' WHERE id=?",id);
            assertNotEquals(0,run(dir,uri,user,password,schema,true,"enrich-reviewed-nse.sql"));
            jdbc.update("UPDATE stocks SET symbol_token='123' WHERE id=?",id);
            assertEquals(0,run(dir,uri,user,password,schema,true,"enrich-reviewed-nse.sql"));
            assertEquals("INE002A01018",jdbc.queryForObject("SELECT isin FROM stocks WHERE id=?",String.class,id));
            assertEquals("Example Company",jdbc.queryForObject("SELECT company_name FROM stocks WHERE id=?",String.class,id));
            assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM instrument_reference_enrichments",Integer.class));
            assertNotEquals(0,run(dir,uri,user,password,schema,true,"enrich-reviewed-nse.sql"));
            assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM instrument_reference_enrichments",Integer.class));
            Files.writeString(dir.resolve("reviewed-calendar.csv"),"exchange,session_date,trading_day,closes_at,source_reference\nNSE,2000-01-03,true,2000-01-03T16:00:00+05:30,synthetic\nNSE,2000-01-02,false,,synthetic\n");
            assertEquals(0,run(dir,uri,user,password,schema,false,"import-reviewed-calendar-file.sql"));
            assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM exchange_calendar_days",Integer.class));
            assertEquals(0,run(dir,uri,user,password,schema,true,"import-reviewed-calendar-file.sql"));
            assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM exchange_calendar_days",Integer.class));
            Files.writeString(dir.resolve("reviewed-calendar.csv"),"exchange,session_date,trading_day,closes_at,source_reference\nNSE,2000-01-03,true,2000-01-03T15:30:00+05:30,synthetic conflict\n");
            assertNotEquals(0,run(dir,uri,user,password,schema,true,"import-reviewed-calendar-file.sql"));
            assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM exchange_calendar_days",Integer.class));
        } finally {
            try {admin.execute("DROP SCHEMA IF EXISTS "+schema+" CASCADE");}
            finally {try(var walk=Files.walk(dir)){for(Path p:walk.sorted(Comparator.reverseOrder()).toList())Files.delete(p);}}
        }
    }
    private static int run(Path dir,URI uri,String user,String password,String schema,boolean apply) throws Exception {
        return run(dir,uri,user,password,schema,apply,"ingest-prepared-daily-feed.sql");
    }
    private static int run(Path dir,URI uri,String user,String password,String schema,boolean apply,String scriptName) throws Exception {
        String psql=System.getenv("EQ_PG_TEST_PSQL");
        if(psql==null || psql.isBlank()) psql=System.getProperty("os.name").startsWith("Windows")?"C:\\Program Files\\PostgreSQL\\18\\bin\\psql.exe":"psql";
        Path script=Path.of("scripts",scriptName).toAbsolutePath();
        var pb=new ProcessBuilder(psql,"-X","-h",uri.getHost(),"-p",Integer.toString(uri.getPort()),"-U",user,"-d","equilytics_test","-w","-v","ON_ERROR_STOP=1","-v","apply="+apply,"-f",script.toString());
        pb.directory(dir.toFile());pb.redirectErrorStream(true);pb.redirectOutput(dir.resolve("psql.log").toFile());
        pb.environment().keySet().removeIf(k->k.toUpperCase(Locale.ROOT).startsWith("PG"));
        pb.environment().put("PGPASSWORD",password);pb.environment().put("PGCLIENTENCODING","UTF8");
        pb.environment().put("PGOPTIONS","-c search_path=pg_temp,"+schema);
        Process p=pb.start();
        if(!p.waitFor(60,TimeUnit.SECONDS)){p.destroyForcibly();p.waitFor(10,TimeUnit.SECONDS);fail("psql integration timed out");}
        return p.exitValue();
    }
}
