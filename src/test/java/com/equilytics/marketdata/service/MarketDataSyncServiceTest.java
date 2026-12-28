package com.equilytics.marketdata.service;

import com.equilytics.common.exception.StockNotFoundException;
import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.marketdata.provider.CandleProvider;
import com.equilytics.common.exception.CandleProviderException;
import com.equilytics.marketdata.repository.InMemoryCandleRepository;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.repository.InMemoryStockRepository;
import com.equilytics.stock.service.StockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static com.equilytics.marketdata.entity.CandleInterval.ONE_DAY;
import static org.junit.jupiter.api.Assertions.*;

class MarketDataSyncServiceTest {

    // daily bars, each stamped at midnight IST (18:30 UTC the day before)
    private static final Instant D1 = Instant.parse("2026-12-14T18:30:00Z");   // 15 Dec
    private static final Instant D2 = Instant.parse("2026-12-15T18:30:00Z");   // 16 Dec
    private static final Instant D3 = Instant.parse("2026-12-16T18:30:00Z");   // 17 Dec
    private static final Instant D4 = Instant.parse("2026-12-17T18:30:00Z");   // 18 Dec, "today"
    private static final Instant FUTURE = Instant.parse("2026-12-19T18:30:00Z");
    private static final Instant NOW = Instant.parse("2026-12-18T10:00:00Z");  // 3:30 pm IST, 18 Dec
    private static final Duration LOOKBACK = Duration.ofDays(30);

    // A hand-made provider: returns what the test sets, and remembers how it was called.
    private static class FakeCandleProvider implements CandleProvider {
        List<Candle> response = List.of();
        RuntimeException failure;   // if set, fetchCandles throws it
        int calls;
        Stock lastStock;
        Instant lastFrom;
        Instant lastTo;

        @Override
        public List<Candle> fetchCandles(Stock stock, CandleInterval interval,
                                         Instant from, Instant to) {
            calls++;
            lastStock = stock;
            lastFrom = from;
            lastTo = to;
            if (failure != null) {
                throw failure;
            }
            return response;
        }
    }

    private StockService stockService;
    private MarketDataService marketDataService;
    private FakeCandleProvider provider;
    private MarketDataSyncService syncService;
    private Long stockId;

    @BeforeEach
    void setUp() {
        stockService = new StockService(new InMemoryStockRepository());
        marketDataService = new MarketDataService(new InMemoryCandleRepository(), stockService);
        provider = new FakeCandleProvider();
        syncService = new MarketDataSyncService(stockService, marketDataService, provider,
                Clock.fixed(NOW, ZoneOffset.UTC));
        stockId = stockService
                .createStock("RELIANCE", "Reliance", Stock.Exchange.NSE, null, null)
                .getId();
    }

    // a valid daily candle with all four prices equal, which keeps the test data simple
    private Candle candle(Long forStockId, Instant ts, String price) {
        BigDecimal p = new BigDecimal(price);
        return new Candle(forStockId, ONE_DAY, ts, p, p, p, p, 1000);
    }

    @Test
    void syncStock_firstSync_fetchesFromLookbackUntilNowAndSaves() {
        provider.response = List.of(candle(stockId, D1, "101"), candle(stockId, D2, "102"));

        int count = syncService.syncStock(stockId, ONE_DAY, LOOKBACK);

        assertEquals(2, count);
        assertEquals("RELIANCE", provider.lastStock.getSymbol());
        assertEquals(NOW.minus(LOOKBACK), provider.lastFrom);
        assertEquals(NOW, provider.lastTo);
        assertEquals(2, marketDataService.getCandles(stockId, ONE_DAY, D1, NOW).size());
    }

    @Test
    void syncStock_alreadyHasCandles_fetchesFromNewestStoredCandle() {
        marketDataService.saveCandles(stockId, ONE_DAY, List.of(
                candle(stockId, D1, "101"),
                candle(stockId, D2, "102")));
        provider.response = List.of(candle(stockId, D3, "103"));

        syncService.syncStock(stockId, ONE_DAY, LOOKBACK);

        assertEquals(D2, provider.lastFrom);   // newest stored, not the one after it
        assertEquals(NOW, provider.lastTo);
    }

    @Test
    void syncStock_refetchedNewestCandle_isOverwrittenNotDuplicated() {
        // today's bar was stored while the market was still open
        marketDataService.saveCandles(stockId, ONE_DAY, List.of(candle(stockId, D4, "100")));
        // the provider now returns the same bar with its final price
        provider.response = List.of(candle(stockId, D4, "105"));

        syncService.syncStock(stockId, ONE_DAY, LOOKBACK);

        List<Candle> stored = marketDataService.getCandles(stockId, ONE_DAY, D1, NOW);
        assertEquals(1, stored.size());
        assertEquals(0, new BigDecimal("105").compareTo(stored.get(0).close()));
    }

    @Test
    void syncStock_providerReturnsNothing_returnsZero() {
        provider.response = List.of();

        assertEquals(0, syncService.syncStock(stockId, ONE_DAY, LOOKBACK));
        assertTrue(marketDataService.getLatestCandleTime(stockId, ONE_DAY).isEmpty());
    }

    @Test
    void syncStock_newestCandleIsInTheFuture_doesNotCallProvider() {
        marketDataService.saveCandles(stockId, ONE_DAY, List.of(candle(stockId, FUTURE, "101")));

        assertEquals(0, syncService.syncStock(stockId, ONE_DAY, LOOKBACK));
        assertEquals(0, provider.calls);
    }

    @Test
    void syncStock_providerFails_exceptionPropagatesAndNothingIsSaved() {
        provider.failure = new CandleProviderException("rate limited");

        assertThrows(CandleProviderException.class, () ->
                syncService.syncStock(stockId, ONE_DAY, LOOKBACK));
        assertTrue(marketDataService.getLatestCandleTime(stockId, ONE_DAY).isEmpty());
    }

    @Test
    void syncStock_providerReturnsCandleOfAnotherStock_throwsAndSavesNothing() {
        provider.response = List.of(
                candle(stockId, D1, "101"),   // fine
                candle(99L, D2, "102"));      // wrong stock

        assertThrows(IllegalArgumentException.class, () ->
                syncService.syncStock(stockId, ONE_DAY, LOOKBACK));
        assertTrue(marketDataService.getLatestCandleTime(stockId, ONE_DAY).isEmpty());
    }

    @Test
    void syncStock_unknownStock_throwsStockNotFoundException_andProviderNotCalled() {
        assertThrows(StockNotFoundException.class, () ->
                syncService.syncStock(99L, ONE_DAY, LOOKBACK));
        assertEquals(0, provider.calls);
    }

    @Test
    void syncStock_inactiveStock_throwsIllegalStateException_andProviderNotCalled() {
        stockService.deactivateStock(stockId);

        assertThrows(IllegalStateException.class, () ->
                syncService.syncStock(stockId, ONE_DAY, LOOKBACK));
        assertEquals(0, provider.calls);
    }

    @Test
    void syncStock_lookbackNotPositive_throwsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () ->
                syncService.syncStock(stockId, ONE_DAY, Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () ->
                syncService.syncStock(stockId, ONE_DAY, Duration.ofDays(-1)));
    }

    @Test
    void syncStock_nullInterval_throwsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () ->
                syncService.syncStock(stockId, null, LOOKBACK));
    }
    @Test
    void dailyJobRequiresProviderToReturnTargetEvenIfAlreadyStored() {
        marketDataService.saveCandles(stockId, ONE_DAY, List.of(candle(stockId,D4,"100")));
        provider.response = List.of(candle(stockId,D3,"101"));
        assertThrows(CandleProviderException.class, () -> syncService.backfillDailyThrough(stockId,D3,NOW,
                java.time.LocalDate.of(2026,12,18),java.time.ZoneId.of("Asia/Kolkata")));
        provider.response = List.of(candle(stockId,D4,"102"));
        assertEquals(1,syncService.backfillDailyThrough(stockId,D3,NOW,
                java.time.LocalDate.of(2026,12,18),java.time.ZoneId.of("Asia/Kolkata")));
        assertEquals(new BigDecimal("102"),marketDataService.getLatestCandles(stockId,ONE_DAY,1).getFirst().close());
    }
}