package com.equilytics.marketdata.service;

import com.equilytics.common.exception.StockNotFoundException;
import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.marketdata.repository.InMemoryCandleRepository;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.repository.InMemoryStockRepository;
import com.equilytics.stock.service.StockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.equilytics.marketdata.entity.CandleInterval.FIVE_MINUTE;
import static com.equilytics.marketdata.entity.CandleInterval.ONE_DAY;
import static org.junit.jupiter.api.Assertions.*;

class MarketDataServiceTest {

    // four consecutive daily bars, each stamped at midnight IST (18:30 UTC the day before)
    private static final Instant D1 = Instant.parse("2026-12-14T18:30:00Z");
    private static final Instant D2 = Instant.parse("2026-12-15T18:30:00Z");
    private static final Instant D3 = Instant.parse("2026-12-16T18:30:00Z");
    private static final Instant D4 = Instant.parse("2026-12-17T18:30:00Z");

    private StockService stockService;
    private MarketDataService service;
    private Long stockId;

    @BeforeEach
    void setUp() {
        stockService = new StockService(new InMemoryStockRepository());
        service = new MarketDataService(new InMemoryCandleRepository(), stockService);
        stockId = stockService
                .createStock("RELIANCE", "Reliance", Stock.Exchange.NSE, null, null)
                .getId();
    }

    // a valid candle with all four prices equal, which keeps the test data simple
    private Candle candle(Long forStockId, CandleInterval interval, Instant ts, String price) {
        BigDecimal p = new BigDecimal(price);
        return new Candle(forStockId, interval, ts, p, p, p, p, 1000);
    }

    // ---- saveCandles ----

    @Test
    void saveCandles_unknownStock_throwsStockNotFoundException() {
        List<Candle> candles = List.of(candle(99L, ONE_DAY, D1, "100"));

        assertThrows(StockNotFoundException.class, () ->
                service.saveCandles(99L, ONE_DAY, candles));
    }

    @Test
    void saveCandles_candleOfAnotherStock_throwsIllegalArgumentException() {
        List<Candle> candles = List.of(candle(99L, ONE_DAY, D1, "100"));

        assertThrows(IllegalArgumentException.class, () ->
                service.saveCandles(stockId, ONE_DAY, candles));
    }

    @Test
    void saveCandles_candleOfAnotherInterval_throwsIllegalArgumentException() {
        List<Candle> candles = List.of(candle(stockId, FIVE_MINUTE, D1, "100"));

        assertThrows(IllegalArgumentException.class, () ->
                service.saveCandles(stockId, ONE_DAY, candles));
    }

    @Test
    void saveCandles_badCandleInBatch_savesNothing() {
        List<Candle> batch = List.of(
                candle(stockId, ONE_DAY, D1, "100"),    // fine
                candle(99L, ONE_DAY, D2, "101"));       // belongs to another stock

        assertThrows(IllegalArgumentException.class, () ->
                service.saveCandles(stockId, ONE_DAY, batch));

        // the good candle in front of the bad one must not have been stored
        assertTrue(service.getCandles(stockId, ONE_DAY, D1, D4).isEmpty());
    }

    @Test
    void saveCandles_nullCandleInList_throwsIllegalArgumentException() {
        List<Candle> withNull = new ArrayList<>();
        withNull.add(null);

        assertThrows(IllegalArgumentException.class, () ->
                service.saveCandles(stockId, ONE_DAY, withNull));
    }

    @Test
    void saveCandles_nullList_throwsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () ->
                service.saveCandles(stockId, ONE_DAY, null));
    }

    @Test
    void saveCandles_emptyList_isHarmless() {
        assertDoesNotThrow(() -> service.saveCandles(stockId, ONE_DAY, List.of()));

        assertTrue(service.getLatestCandleTime(stockId, ONE_DAY).isEmpty());
    }

    // ---- getCandles ----

    @Test
    void getCandles_returnsSavedCandlesOldestFirst() {
        service.saveCandles(stockId, ONE_DAY, List.of(
                candle(stockId, ONE_DAY, D3, "103"),
                candle(stockId, ONE_DAY, D1, "101"),
                candle(stockId, ONE_DAY, D2, "102")));

        List<Instant> times = service.getCandles(stockId, ONE_DAY, D1, D4).stream()
                .map(Candle::timestamp)
                .toList();

        assertEquals(List.of(D1, D2, D3), times);
    }

    @Test
    void getCandles_fromEqualsTo_returnsCandleAtThatInstant() {
        service.saveCandles(stockId, ONE_DAY, List.of(
                candle(stockId, ONE_DAY, D1, "101"),
                candle(stockId, ONE_DAY, D2, "102")));

        List<Candle> result = service.getCandles(stockId, ONE_DAY, D2, D2);

        assertEquals(1, result.size());
        assertEquals(D2, result.get(0).timestamp());
    }

    @Test
    void getCandles_fromAfterTo_throwsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () ->
                service.getCandles(stockId, ONE_DAY, D3, D1));
    }

    @Test
    void getCandles_nullFrom_throwsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () ->
                service.getCandles(stockId, ONE_DAY, null, D4));
    }

    @Test
    void getCandles_unknownStock_throwsStockNotFoundException() {
        assertThrows(StockNotFoundException.class, () ->
                service.getCandles(99L, ONE_DAY, D1, D4));
    }

    @Test
    void getCandles_inactiveStock_stillReturnsHistory() {
        service.saveCandles(stockId, ONE_DAY, List.of(candle(stockId, ONE_DAY, D1, "101")));
        stockService.deactivateStock(stockId);

        assertEquals(1, service.getCandles(stockId, ONE_DAY, D1, D4).size());
    }

    // ---- getLatestCandleTime ----

    @Test
    void getLatestCandleTime_noCandles_isEmpty() {
        assertTrue(service.getLatestCandleTime(stockId, ONE_DAY).isEmpty());
    }

    @Test
    void getLatestCandleTime_returnsNewestCandleTime() {
        service.saveCandles(stockId, ONE_DAY, List.of(
                candle(stockId, ONE_DAY, D1, "101"),
                candle(stockId, ONE_DAY, D3, "103"),
                candle(stockId, ONE_DAY, D2, "102")));

        assertEquals(Optional.of(D3), service.getLatestCandleTime(stockId, ONE_DAY));
    }

    @Test
    void getLatestCandleTime_unknownStock_throwsStockNotFoundException() {
        assertThrows(StockNotFoundException.class, () ->
                service.getLatestCandleTime(99L, ONE_DAY));
    }
}