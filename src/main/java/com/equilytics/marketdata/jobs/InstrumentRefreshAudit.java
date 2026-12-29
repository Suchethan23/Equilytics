package com.equilytics.marketdata.jobs;

import org.springframework.jdbc.core.JdbcTemplate;
import java.time.*;
import java.util.List;

/** Persistent refresh evidence; callers serialize refreshes before recovering attempts. */
public final class InstrumentRefreshAudit {
    private final JdbcTemplate jdbc;
    InstrumentRefreshAudit(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    boolean remoteDue(Instant now) {
        LocalDate date = now.atZone(ZoneId.of("Asia/Kolkata")).toLocalDate();
        return !Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM instrument_refresh_attempts
                    WHERE exchange='NSE' AND source='ANGEL_REMOTE' AND
                    ((request_date=? AND status IN ('ACCEPTED','UNCHANGED')) OR started_at>?))
                """, Boolean.class, date, JobStore.utc(now.minus(Duration.ofHours(1)))));
    }
    void recover(Instant now) {
        jdbc.update("""
                UPDATE instrument_refresh_attempts SET status='INTERRUPTED',
                    finished_at=GREATEST(started_at,?),error_code='INTERRUPTED'
                WHERE exchange='NSE' AND status='RUNNING'
                """, JobStore.utc(now));
    }
    long start(boolean remote, Instant now) {
        return jdbc.queryForObject("""
                INSERT INTO instrument_refresh_attempts(exchange,source,request_date,started_at,status)
                VALUES ('NSE',?,?,?,'RUNNING') RETURNING id
                """, Long.class, remote ? "ANGEL_REMOTE" : "LOCAL",
                now.atZone(ZoneId.of("Asia/Kolkata")).toLocalDate(), JobStore.utc(now));
    }
    void finish(long id, String status, String errorCode, Long runId, Instant now) {
        jdbc.update("""
                UPDATE instrument_refresh_attempts SET status=?,error_code=?,run_id=?,
                    finished_at=GREATEST(started_at,?) WHERE id=? AND status='RUNNING'
                """, status,errorCode,runId,JobStore.utc(now),id);
    }
    public record Attempt(long id, String source, LocalDate requestDate, Instant startedAt,
                   Instant finishedAt, String status, String errorCode, Long runId) {}
    List<Attempt> recent() {
        return jdbc.query("""
                SELECT * FROM instrument_refresh_attempts WHERE exchange='NSE' ORDER BY id DESC LIMIT 20
                """, (r,n)-> {
            var end=r.getObject("finished_at",OffsetDateTime.class);
            return new Attempt(r.getLong("id"),r.getString("source"),r.getObject("request_date",LocalDate.class),
                    r.getObject("started_at",OffsetDateTime.class).toInstant(),end==null?null:end.toInstant(),
                    r.getString("status"),r.getString("error_code"),r.getObject("run_id",Long.class));
        });
    }
}
