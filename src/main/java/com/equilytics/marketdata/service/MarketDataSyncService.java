package com.equilytics.marketdata.service;

import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.marketdata.provider.CandleProvider;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.service.StockService;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

public class MarketDataSyncService {

    private static final Duration MAX_BACKFILL_RANGE =
            Duration.ofDays(1827);

    private static final Duration MAX_INTRADAY_BACKFILL_RANGE =
            Duration.ofDays(30);

    private final StockService stockService;
    private final MarketDataService marketDataService;
    private final CandleProvider candleProvider;
    private final Clock clock;
    private final java.util.function.Consumer<Stock> identityCheck;

    public MarketDataSyncService(
            StockService stockService,
            MarketDataService marketDataService,
            CandleProvider candleProvider,
            Clock clock) {

        this(stockService,marketDataService,candleProvider,clock,stock -> {});
    }

    public MarketDataSyncService(StockService stockService, MarketDataService marketDataService,
                                 CandleProvider candleProvider, Clock clock,
                                 java.util.function.Consumer<Stock> identityCheck) {
        this.identityCheck = java.util.Objects.requireNonNull(identityCheck);
        this.stockService = stockService;
        this.marketDataService = marketDataService;
        this.candleProvider = candleProvider;
        this.clock = clock;
    }

    // Incremental synchronization.
    // initialLookback is used only when no candles exist.
    public synchronized int syncStock(
            Long stockId,
            CandleInterval interval,
            Duration initialLookback) {

        requireNonNull(stockId, "stockId");
        requireNonNull(interval, "interval");

        if (initialLookback == null
                || initialLookback.isZero()
                || initialLookback.isNegative()) {

            throw new IllegalArgumentException(
                    "initialLookback must be positive");
        }

        Stock stock = getActiveStock(stockId);

        Instant to = clock.instant();

        Instant from = marketDataService
                .getLatestCandleTime(stockId, interval)
                .orElse(to.minus(initialLookback));

        if (from.isAfter(to)) {
            return 0;
        }

        return fetchAndSave(stock, interval, from, to);
    }

    // Explicit historical backfill.
    // Does not depend on the latest stored candle.
    public synchronized int backfillStock(
            Long stockId,
            CandleInterval interval,
            Instant from,
            Instant to) {

        requireNonNull(stockId, "stockId");
        requireNonNull(interval, "interval");
        requireNonNull(from, "from");
        requireNonNull(to, "to");

        if (!from.isBefore(to)) {
            throw new IllegalArgumentException(
                    "from must be before to");
        }

        if (to.isAfter(clock.instant())) {
            throw new IllegalArgumentException(
                    "to must not be in the future");
        }

        Duration requestedRange = Duration.between(from, to);

        Duration maxRange = interval == CandleInterval.ONE_DAY
                ? MAX_BACKFILL_RANGE
                : MAX_INTRADAY_BACKFILL_RANGE;

        if (requestedRange.compareTo(maxRange) > 0) {
            throw new IllegalArgumentException(
                    "Requested historical range exceeds "
                            + maxRange.toDays()
                            + " days for interval "
                            + interval
            );
        }

        Stock stock = getActiveStock(stockId);

        return fetchAndSave(stock, interval, from, to);
    }

    // Scheduled daily work must actually receive the requested session from the provider.
    // A previous provisional candle in storage is not evidence of a successful refresh.
    public synchronized int backfillDailyThrough(Long stockId, Instant from, Instant to,
                                                 LocalDate session, ZoneId zone) {
        if (!from.isBefore(to) || to.isAfter(clock.instant()) ||
                Duration.between(from,to).compareTo(MAX_BACKFILL_RANGE)>0) {
            throw new IllegalArgumentException("Invalid daily job range");
        }
        Stock stock = getActiveStock(stockId);
        List<Candle> candles = candleProvider.fetchCandles(stock,CandleInterval.ONE_DAY,from,to);
        marketDataService.saveCandles(stockId,CandleInterval.ONE_DAY,candles);
        if (candles.stream().noneMatch(c -> c.timestamp().atZone(zone).toLocalDate().equals(session))) {
            throw new com.equilytics.common.exception.CandleProviderException("Requested daily session not returned");
        }
        return candles.size();
    }

    private int fetchAndSave(
            Stock stock,
            CandleInterval interval,
            Instant from,
            Instant to) {

        List<Candle> candles = candleProvider.fetchCandles(
                stock,
                interval,
                from,
                to
        );

        marketDataService.saveCandles(
                stock.getId(),
                interval,
                candles
        );

        return candles.size();
    }

    private Stock getActiveStock(Long stockId) {

        Stock stock = stockService.getStockById(stockId);

        if (!stock.isActive()) {
            throw new IllegalStateException(
                    "Stock is inactive: " + stock.getSymbol());
        }

        identityCheck.accept(stock);
        return stock;
    }

    private static void requireNonNull(
            Object value,
            String name) {

        if (value == null) {
            throw new IllegalArgumentException(
                    name + " must not be null");
        }
    }
}