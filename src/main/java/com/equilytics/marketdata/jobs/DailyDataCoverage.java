package com.equilytics.marketdata.jobs;

import com.equilytics.stock.entity.Stock;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.*;

/** Actual candle presence, not a claim of finality or historical continuity. */
public final class DailyDataCoverage {
    private final JdbcTemplate jdbc;
    DailyDataCoverage(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public record Status(Stock.Exchange exchange, LocalDate targetSession, long eligible,
                  long withAnyDailyHistory, Long withTargetCandle, Long missingTargetCandle) {}
    Status status(Stock.Exchange exchange, LocalDate target) {
        var zone = ExchangeCalendarService.zone(exchange);
        var start = target == null ? null : JobStore.utc(target.atStartOfDay(zone).toInstant());
        var end = target == null ? null : JobStore.utc(target.plusDays(1).atStartOfDay(zone).toInstant());
        return jdbc.queryForObject("""
                WITH eligible AS (
                    SELECT s.id FROM stocks s WHERE s.exchange=? AND s.active
                    AND s.symbol_token IS NOT NULL AND btrim(s.symbol_token)<>''
                    AND NOT EXISTS (SELECT 1 FROM stocks other WHERE other.exchange=s.exchange AND other.symbol_token=s.symbol_token AND other.id<>s.id)
                    AND NOT EXISTS (SELECT 1 FROM instrument_master_reviews r WHERE r.stock_id=s.id
                        AND r.run_id=(SELECT id FROM instrument_master_runs WHERE exchange=s.exchange ORDER BY id DESC LIMIT 1))
                ), counts AS (
                    SELECT count(*) AS eligible,
                    count(*) FILTER (WHERE EXISTS (SELECT 1 FROM candles c WHERE c.stock_id=e.id AND c.candle_interval='ONE_DAY')) AS history,
                    count(*) FILTER (WHERE EXISTS (SELECT 1 FROM candles c WHERE c.stock_id=e.id AND c.candle_interval='ONE_DAY'
                        AND c.candle_time>=CAST(? AS timestamptz) AND c.candle_time<CAST(? AS timestamptz))) AS present
                    FROM eligible e
                ) SELECT * FROM counts
                """, (r,n) -> new Status(exchange,target,r.getLong("eligible"),r.getLong("history"),
                target == null ? null : r.getLong("present"),target == null ? null : r.getLong("eligible")-r.getLong("present")),
                exchange.name(),start,end);
    }
    public record StagedBatch(long id, String exchange, LocalDate sessionDate, Instant stagedAt, int rowCount,
                       long candidateMatches) {}
    java.util.List<StagedBatch> recentStaging() {
        // A symbol+ISIN match is a candidate only; never a verified historical mapping.
        return jdbc.query("""
                SELECT b.id,b.exchange,b.session_date,b.staged_at,b.row_count,
                (SELECT count(*) FROM daily_feed_rows r WHERE r.batch_id=b.id AND EXISTS (
                    SELECT 1 FROM stocks s WHERE s.exchange=b.exchange AND s.active AND s.symbol=r.symbol AND s.isin=r.isin
                    AND NOT EXISTS (SELECT 1 FROM stocks other WHERE other.exchange=s.exchange AND other.symbol_token=s.symbol_token AND other.id<>s.id)
                    AND NOT EXISTS (SELECT 1 FROM instrument_master_reviews v WHERE v.stock_id=s.id AND v.run_id=(
                        SELECT id FROM instrument_master_runs WHERE exchange=s.exchange ORDER BY id DESC LIMIT 1)))) AS matches
                FROM (SELECT * FROM daily_feed_batches ORDER BY id DESC LIMIT 10) b ORDER BY b.id DESC
                """,(r,n)->new StagedBatch(r.getLong("id"),r.getString("exchange"),r.getObject("session_date",LocalDate.class),
                r.getObject("staged_at",OffsetDateTime.class).toInstant(),r.getInt("row_count"),r.getLong("matches")));
    }
    public record Finality(Stock.Exchange exchange, LocalDate targetSession, Long confirmedTargetCandles) {}
    Finality finality(Stock.Exchange exchange, LocalDate target) {
        if (target == null) return new Finality(exchange,null,null);
        Long count = jdbc.queryForObject("""
                SELECT count(*) FROM daily_candle_confirmations f JOIN stocks s ON s.id=f.stock_id
                WHERE f.exchange=? AND f.session_date=? AND s.exchange=f.exchange AND s.active
                AND s.symbol=f.symbol AND s.symbol_token=f.provider_token AND (s.isin IS NULL OR s.isin=f.isin)
                AND NOT EXISTS (SELECT 1 FROM stocks other WHERE other.exchange=s.exchange AND other.id<>s.id
                    AND (other.symbol_token=s.symbol_token OR other.isin=f.isin))
                AND NOT EXISTS (SELECT 1 FROM instrument_master_reviews r WHERE r.stock_id=s.id
                    AND r.run_id=(SELECT id FROM instrument_master_runs WHERE exchange=s.exchange ORDER BY id DESC LIMIT 1))
                """,Long.class,exchange.name(),target);
        return new Finality(exchange,target,count);
    }
    public record Promotion(long batchId, String exchange, LocalDate sessionDate, Instant promotedAt,
                            int insertedCount, int matchedCount) {}
    java.util.List<Promotion> recentPromotions() {
        return jdbc.query("""
                SELECT p.*,b.exchange,b.session_date FROM daily_feed_promotions p JOIN daily_feed_batches b ON b.id=p.batch_id
                ORDER BY p.promoted_at DESC,p.batch_id DESC LIMIT 10
                """,(r,n)->new Promotion(r.getLong("batch_id"),r.getString("exchange"),r.getObject("session_date",LocalDate.class),
                r.getObject("promoted_at",OffsetDateTime.class).toInstant(),r.getInt("inserted_count"),r.getInt("matched_count")));
    }
}
