package com.equilytics.marketdata.repository;

import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static com.equilytics.marketdata.entity.CandleInterval.FIVE_MINUTE;
import static com.equilytics.marketdata.entity.CandleInterval.ONE_DAY;
import static org.junit.jupiter.api.Assertions.*;

class InMemoryCandleRepositoryTest {

    // four consecutive daily bars, each stamped at midnight IST (18:30 UTC the day before)
    private static final Instant D1 = Instant.parse("2026-12-14T18:30:00Z");
    private static final Instant D2 = Instant.parse("2026-12-15T18:30:00Z");
    private static final Instant D3 = Instant.parse("2026-12-16T18:30:00Z");
    private static final Instant D4 = Instant.parse("2026-12-17T18:30:00Z");

    private InMemoryCandleRepository repo;

    @BeforeEach
    void setUp() {
        repo = new InMemoryCandleRepository();
    }

    // a valid candle with all four prices equal, which keeps the test data simple
    private Candle candle(long stockId, CandleInterval interval, Instant ts, String price) {
        BigDecimal p = new BigDecimal(price);
        return new Candle(stockId, interval, ts, p, p, p, p, 1000);
    }

    private List<Instant> timestamps(List<Candle> candles) {
        return candles.stream().map(Candle::timestamp).toList();
    }

    @Test
    void find_returnsCandlesOldestFirst() {
        repo.saveAll(List.of(
                candle(1L, ONE_DAY, D3, "103"),
                candle(1L, ONE_DAY, D1, "101"),
                candle(1L, ONE_DAY, D2, "102")));

        List<Candle> result = repo.find(1L, ONE_DAY, D1, D4);

        assertEquals(List.of(D1, D2, D3), timestamps(result));
    }

    @Test
    void saveAll_sameIdentityTwice_overwritesInsteadOfDuplicating() {
        repo.saveAll(List.of(candle(1L, ONE_DAY, D1, "100")));
        repo.saveAll(List.of(candle(1L, ONE_DAY, D1, "105")));

        assertEquals(1, repo.count(1L, ONE_DAY));
        Candle stored = repo.find(1L, ONE_DAY, D1, D1).get(0);
        assertEquals(0, new BigDecimal("105").compareTo(stored.close()));
    }

    @Test
    void saveAll_sameIdentityTwiceInOneBatch_laterOneWins() {
        repo.saveAll(List.of(
                candle(1L, ONE_DAY, D1, "100"),
                candle(1L, ONE_DAY, D1, "105")));

        assertEquals(1, repo.count(1L, ONE_DAY));
        Candle stored = repo.find(1L, ONE_DAY, D1, D1).get(0);
        assertEquals(0, new BigDecimal("105").compareTo(stored.close()));
    }

    @Test
    void find_boundariesAreInclusive() {
        repo.saveAll(List.of(
                candle(1L, ONE_DAY, D1, "101"),
                candle(1L, ONE_DAY, D2, "102"),
                candle(1L, ONE_DAY, D3, "103"),
                candle(1L, ONE_DAY, D4, "104")));

        List<Candle> result = repo.find(1L, ONE_DAY, D2, D3);

        assertEquals(List.of(D2, D3), timestamps(result));
    }

    @Test
    void find_otherStockOrInterval_isNotIncluded() {
        repo.saveAll(List.of(
                candle(1L, ONE_DAY, D1, "101"),
                candle(2L, ONE_DAY, D1, "201"),        // different stock
                candle(1L, FIVE_MINUTE, D1, "111")));  // different interval

        List<Candle> result = repo.find(1L, ONE_DAY, D1, D4);

        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).stockId());
        assertEquals(ONE_DAY, result.get(0).interval());
    }

    @Test
    void find_noData_returnsEmptyList() {
        assertEquals(List.of(), repo.find(1L, ONE_DAY, D1, D4));
    }

    @Test
    void findLatestTimestamp_noData_isEmpty() {
        assertTrue(repo.findLatestTimestamp(1L, ONE_DAY).isEmpty());
    }

    @Test
    void findLatestTimestamp_returnsNewestOfThatStockOnly() {
        repo.saveAll(List.of(
                candle(1L, ONE_DAY, D1, "101"),
                candle(1L, ONE_DAY, D3, "103"),
                candle(1L, ONE_DAY, D2, "102"),
                candle(2L, ONE_DAY, D4, "204")));   // newer, but another stock

        assertEquals(Optional.of(D3), repo.findLatestTimestamp(1L, ONE_DAY));
    }

    @Test
    void count_countsOnlyThatStockAndInterval() {
        repo.saveAll(List.of(
                candle(1L, ONE_DAY, D1, "101"),
                candle(1L, ONE_DAY, D2, "102"),
                candle(1L, ONE_DAY, D3, "103"),
                candle(2L, ONE_DAY, D1, "201")));

        assertEquals(3, repo.count(1L, ONE_DAY));
        assertEquals(1, repo.count(2L, ONE_DAY));
        assertEquals(0, repo.count(3L, ONE_DAY));
        assertEquals(0, repo.count(1L, FIVE_MINUTE));
    }
}