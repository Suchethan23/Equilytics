package com.equilytics.marketdata.repository;

import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static com.equilytics.marketdata.entity.CandleInterval.FIVE_MINUTE;
import static com.equilytics.marketdata.entity.CandleInterval.ONE_DAY;
import static org.junit.jupiter.api.Assertions.*;

class InMemoryCandleRepositoryLatestTest {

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

    private List<Instant> times(List<Candle> candles) {
        return candles.stream().map(Candle::timestamp).toList();
    }

    @Test
    void findLatest_returnsTheNewestCandlesOldestFirst() {
        repo.saveAll(List.of(
                candle(1L, ONE_DAY, D3, "103"),
                candle(1L, ONE_DAY, D1, "101"),
                candle(1L, ONE_DAY, D4, "104"),
                candle(1L, ONE_DAY, D2, "102")));

        assertEquals(List.of(D3, D4), times(repo.findLatest(1L, ONE_DAY, 2)));
    }

    @Test
    void findLatest_countOfOne_isTheNewestCandle() {
        repo.saveAll(List.of(candle(1L, ONE_DAY, D1, "101"), candle(1L, ONE_DAY, D2, "102")));

        assertEquals(List.of(D2), times(repo.findLatest(1L, ONE_DAY, 1)));
    }

    @Test
    void findLatest_fewerStoredThanCount_returnsAllOfThem() {
        repo.saveAll(List.of(candle(1L, ONE_DAY, D2, "102"), candle(1L, ONE_DAY, D1, "101")));

        assertEquals(List.of(D1, D2), times(repo.findLatest(1L, ONE_DAY, 10)));
    }

    @Test
    void findLatest_ignoresOtherStocksAndIntervals() {
        repo.saveAll(List.of(
                candle(1L, ONE_DAY, D1, "101"),
                candle(2L, ONE_DAY, D4, "204"),          // another stock, newer
                candle(1L, FIVE_MINUTE, D4, "114")));    // another interval, newer

        assertEquals(List.of(D1), times(repo.findLatest(1L, ONE_DAY, 5)));
    }

    @Test
    void findLatest_nothingStored_returnsEmptyList() {
        assertEquals(List.of(), repo.findLatest(1L, ONE_DAY, 5));
    }
}