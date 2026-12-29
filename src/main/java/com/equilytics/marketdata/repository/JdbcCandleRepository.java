package com.equilytics.marketdata.repository;

import com.equilytics.marketdata.entity.Candle;
import com.equilytics.common.exception.ConfirmedCandleConflictException;
import org.springframework.dao.DataAccessException;
import com.equilytics.marketdata.entity.CandleInterval;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
@Profile("!test")
public class JdbcCandleRepository
        implements CandleRepository {

    private static final int BATCH_SIZE = 500;

    private final JdbcTemplate jdbcTemplate;

    public JdbcCandleRepository(
            JdbcTemplate jdbcTemplate) {

        this.jdbcTemplate = jdbcTemplate;
    }

    private record CandleKey(
            Long stockId,
            CandleInterval interval,
            Instant timestamp
    ) {
    }

    private static final RowMapper<Candle> ROW_MAPPER =
            (rs, rowNum) -> new Candle(
                    rs.getLong("stock_id"),
                    CandleInterval.valueOf(
                            rs.getString("candle_interval")),
                    rs.getObject(
                            "candle_time",
                            OffsetDateTime.class
                    ).toInstant(),
                    rs.getBigDecimal("open_price"),
                    rs.getBigDecimal("high_price"),
                    rs.getBigDecimal("low_price"),
                    rs.getBigDecimal("close_price"),
                    rs.getLong("volume")
            );

    // Insert or update historical candles

    @Override
    @Transactional
    public void saveAll(List<Candle> candles) {

        if (candles.isEmpty()) {
            return;
        }

        Map<CandleKey, Candle> unique =
                new LinkedHashMap<>();

        for (Candle candle : candles) {

            CandleKey key = new CandleKey(
                    candle.stockId(),
                    candle.interval(),
                    candle.timestamp()
            );

            unique.put(key, candle);
        }

        String sql = """
                INSERT INTO candles (
                    stock_id,
                    candle_interval,
                    candle_time,
                    open_price,
                    high_price,
                    low_price,
                    close_price,
                    volume
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (
                    stock_id,
                    candle_interval,
                    candle_time
                )
                DO UPDATE SET
                    open_price = EXCLUDED.open_price,
                    high_price = EXCLUDED.high_price,
                    low_price = EXCLUDED.low_price,
                    close_price = EXCLUDED.close_price,
                    volume = EXCLUDED.volume
                """;

        try {
            jdbcTemplate.batchUpdate(
                    sql,
                    unique.values(),
                    BATCH_SIZE,
                    (ps, candle) -> {

                        ps.setLong(1, candle.stockId());

                        ps.setString(
                                2,
                                candle.interval().name()
                        );

                        ps.setObject(
                                3,
                                toUtc(candle.timestamp())
                        );

                        ps.setBigDecimal(4, candle.open());
                        ps.setBigDecimal(5, candle.high());
                        ps.setBigDecimal(6, candle.low());
                        ps.setBigDecimal(7, candle.close());
                        ps.setLong(8, candle.volume());
                    }
            );
        } catch (DataAccessException ex) {
            if (ConfirmedCandleConflictException.isDatabaseConflict(ex))
                throw new ConfirmedCandleConflictException(ex);
            throw ex;
        }
    }

    // Retrieve candles within a date range

    @Override
    public List<Candle> find(
            Long stockId,
            CandleInterval interval,
            Instant from,
            Instant to) {

        String sql = """
                SELECT *
                FROM candles
                WHERE stock_id = ?
                  AND candle_interval = ?
                  AND candle_time >= ?
                  AND candle_time <= ?
                ORDER BY candle_time ASC
                """;

        return jdbcTemplate.query(
                sql,
                ROW_MAPPER,
                stockId,
                interval.name(),
                toUtc(from),
                toUtc(to)
        );
    }

    // Retrieve latest stored timestamp

    @Override
    public Optional<Instant> findLatestTimestamp(
            Long stockId,
            CandleInterval interval) {

        String sql = """
                SELECT MAX(candle_time)
                FROM candles
                WHERE stock_id = ?
                  AND candle_interval = ?
                """;

        OffsetDateTime latest =
                jdbcTemplate.queryForObject(
                        sql,
                        OffsetDateTime.class,
                        stockId,
                        interval.name()
                );

        return Optional.ofNullable(latest)
                .map(OffsetDateTime::toInstant);
    }

    // Count stored candles

    @Override
    public long count(
            Long stockId,
            CandleInterval interval) {

        String sql = """
                SELECT COUNT(*)
                FROM candles
                WHERE stock_id = ?
                  AND candle_interval = ?
                """;

        Long result = jdbcTemplate.queryForObject(
                sql,
                Long.class,
                stockId,
                interval.name()
        );

        return result == null ? 0L : result;
    }

    // Retrieve latest N candles, oldest first

    @Override
    public List<Candle> findLatest(
            Long stockId,
            CandleInterval interval,
            int count) {

        if (count < 0) {
            throw new IllegalArgumentException(
                    "count must not be negative"
            );
        }

        if (count == 0) {
            return List.of();
        }

        String sql = """
                SELECT *
                FROM (
                    SELECT *
                    FROM candles
                    WHERE stock_id = ?
                      AND candle_interval = ?
                    ORDER BY candle_time DESC
                    LIMIT ?
                ) latest
                ORDER BY candle_time ASC
                """;

        return jdbcTemplate.query(
                sql,
                ROW_MAPPER,
                stockId,
                interval.name(),
                count
        );
    }

    private static OffsetDateTime toUtc(
            Instant instant) {

        return instant.atOffset(ZoneOffset.UTC);
    }
}