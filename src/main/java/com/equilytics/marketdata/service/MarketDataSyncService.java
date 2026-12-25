package com.equilytics.marketdata.service;

import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.marketdata.provider.CandleProvider;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.service.StockService;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

public class MarketDataSyncService {

    private final StockService stockService;
    private final MarketDataService marketDataService;
    private final CandleProvider candleProvider;
    private final Clock clock;

    public MarketDataSyncService(StockService stockService,
                                 MarketDataService marketDataService,
                                 CandleProvider candleProvider,
                                 Clock clock) {
        this.stockService = stockService;
        this.marketDataService = marketDataService;
        this.candleProvider = candleProvider;
        this.clock = clock;
    }

    // Brings one stock up to date. Returns how many candles were fetched and saved.
    // initialLookback is only used when nothing is stored yet.
    public int syncStock(Long stockId, CandleInterval interval, Duration initialLookback) {
        requireNonNull(stockId, "stockId");
        requireNonNull(interval, "interval");
        if (initialLookback == null || initialLookback.isZero() || initialLookback.isNegative()) {
            throw new IllegalArgumentException("initialLookback must be positive");
        }

        Stock stock = stockService.getStockById(stockId);   // throws StockNotFoundException
        if (!stock.isActive()) {
            throw new IllegalStateException("Stock is inactive: " + stock.getSymbol());
        }

        Instant to = clock.instant();
        Instant from = marketDataService.getLatestCandleTime(stockId, interval)
                .orElse(to.minus(initialLookback));

        if (from.isAfter(to)) {
            return 0;   // nothing newer than what we already have
        }

        List<Candle> candles = candleProvider.fetchCandles(stock, interval, from, to);
        marketDataService.saveCandles(stockId, interval, candles);
        return candles.size();
    }

    private static void requireNonNull(Object value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + " must not be null");
        }
    }
}