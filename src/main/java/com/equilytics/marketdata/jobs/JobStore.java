package com.equilytics.marketdata.jobs;

import com.equilytics.marketdata.entity.CandleInterval;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import java.time.*;
import java.util.*;

/** PostgreSQL is the durable queue; no provider calls occur inside a DB transaction. */
final class JobStore {
    private final JdbcTemplate jdbc;
    static final int MAX_ATTEMPTS = 3;
    JobStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    static OffsetDateTime utc(Instant t) { return t.atOffset(ZoneOffset.UTC); }
    private static final RowMapper<MarketDataJob> ROW = (r,n) -> new MarketDataJob(
            r.getLong("id"), r.getLong("stock_id"), CandleInterval.valueOf(r.getString("candle_interval")),
            r.getString("kind"), r.getObject("request_date", LocalDate.class),
            r.getObject("range_from", OffsetDateTime.class).toInstant(),
            r.getObject("range_to", OffsetDateTime.class).toInstant(), r.getString("status"),
            r.getInt("attempts"), r.getObject("updated_at", OffsetDateTime.class).toInstant(),
            r.getObject("candles_fetched", Integer.class), r.getString("error_code"));

    Optional<MarketDataJob> enqueue(long stockId, CandleInterval interval, String kind, LocalDate date,
                                    Instant from, Instant to) {
        jdbc.update("""
                INSERT INTO market_data_jobs(stock_id,candle_interval,kind,request_date,range_from,range_to,status)
                VALUES (?,?,?,?,?,?,'PENDING') ON CONFLICT DO NOTHING
                """, stockId, interval.name(), kind, date, utc(from), utc(to));
        return jdbc.query("""
                SELECT * FROM market_data_jobs WHERE stock_id=? AND candle_interval=? AND
                  (status IN ('PENDING','RUNNING','RETRY') OR (kind=? AND request_date=?))
                ORDER BY CASE WHEN status IN ('PENDING','RUNNING','RETRY') THEN 0 ELSE 1 END, id DESC LIMIT 1
                """, ROW, stockId, interval.name(), kind, date).stream().findFirst();
    }
    Optional<MarketDataJob> find(long id) {
        return jdbc.query("SELECT * FROM market_data_jobs WHERE id=?", ROW,id).stream().findFirst();
    }
    List<MarketDataJob> recent() {
        return jdbc.query("SELECT * FROM market_data_jobs ORDER BY updated_at DESC,id DESC LIMIT 50", ROW);
    }
    Map<String,Long> counts() {
        Map<String,Long> counts = new TreeMap<>();
        jdbc.query("SELECT status,count(*) AS n FROM market_data_jobs GROUP BY status", r -> {
            counts.put(r.getString("status"),r.getLong("n"));
        });
        return counts;
    }
    // Called only while the global worker advisory lock is held. A crashed process loses that lock.
    void recover() {
        jdbc.update("""
                UPDATE market_data_jobs SET status=CASE WHEN attempts>=? THEN 'FAILED' ELSE 'RETRY' END,
                available_at=now(),updated_at=now(),error_code='WORKER_INTERRUPTED' WHERE status='RUNNING'
                """, MAX_ATTEMPTS);
    }
    boolean providerPaused() {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM market_data_jobs WHERE error_code='PROVIDER_AUTH' AND available_at>now())",Boolean.class));
    }
    Optional<MarketDataJob> claim() {
        return jdbc.query("""
                UPDATE market_data_jobs SET status='RUNNING',attempts=attempts+1,updated_at=now()
                WHERE id=(SELECT id FROM market_data_jobs WHERE status IN ('PENDING','RETRY')
                    AND available_at<=now() ORDER BY CASE kind WHEN 'HISTORY' THEN 0 ELSE 1 END,available_at,id
                    LIMIT 1 FOR UPDATE SKIP LOCKED) RETURNING *
                """, ROW).stream().findFirst();
    }
    void deferForBudget(MarketDataJob job, Instant reset) {
        jdbc.update("UPDATE market_data_jobs SET status='RETRY',attempts=attempts-1,error_code='LOCAL_BUDGET',available_at=?,updated_at=now() WHERE id=? AND status='RUNNING' AND attempts=?",
                utc(reset),job.id(),job.attempts());
    }
    void finish(MarketDataJob job, String status, Integer count, String code, Instant available) {
        jdbc.update("""
                UPDATE market_data_jobs SET status=?,candles_fetched=?,error_code=?,available_at=?,updated_at=now()
                WHERE id=? AND status='RUNNING' AND attempts=?
                """,status,count,code,utc(available),job.id(),job.attempts());
    }
}
