package com.equilytics.marketdata.service;

import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.marketdata.repository.CandleRepository;
import com.equilytics.stock.service.StockService;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;


@Service
public class MarketDataService {

    private final CandleRepository candleRepository;
    private final StockService stockService;

    public MarketDataService(CandleRepository candleRepository, StockService stockService) {
        this.candleRepository = candleRepository;
        this.stockService = stockService;
    }

    public void saveCandles(Long stockId, CandleInterval interval, List<Candle> candles) {
        requireNonNull(stockId, "stockId");
        requireNonNull(interval, "interval");
        requireNonNull(candles, "candles");

        // Check every candle before saving any, so a bad batch is rejected whole
        // instead of being half saved.
        for (Candle candle : candles) {
            if (candle == null) {
                throw new IllegalArgumentException("Candle list must not contain null");
            }
            if (!stockId.equals(candle.stockId())) {
                throw new IllegalArgumentException("Candle belongs to stock "
                        + candle.stockId() + ", not " + stockId);
            }
            if (candle.interval() != interval) {
                throw new IllegalArgumentException("Candle interval is "
                        + candle.interval() + ", not " + interval);
            }
        }

        stockService.getStockById(stockId);   // throws StockNotFoundException if missing

        candleRepository.saveAll(candles);    // an empty list does nothing
    }

    public List<Candle> getCandles(Long stockId, CandleInterval interval,
                                   Instant from, Instant to) {
        requireNonNull(stockId, "stockId");
        requireNonNull(interval, "interval");
        requireNonNull(from, "from");
        requireNonNull(to, "to");
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("from must not be after to");
        }

        stockService.getStockById(stockId);

        return candleRepository.find(stockId, interval, from, to);
    }

    public Optional<Instant> getLatestCandleTime(Long stockId, CandleInterval interval) {
        requireNonNull(stockId, "stockId");
        requireNonNull(interval, "interval");

        stockService.getStockById(stockId);

        return candleRepository.findLatestTimestamp(stockId, interval);
    }

    private static void requireNonNull(Object value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + " must not be null");
        }
    }

    public List<Candle> getLatestCandles(Long stockId, CandleInterval interval, int count) {
        requireNonNull(stockId, "stockId");
        requireNonNull(interval, "interval");
        if (count < 1) {
            throw new IllegalArgumentException("count must be at least 1");
        }

        stockService.getStockById(stockId);   // throws StockNotFoundException if missing

        return candleRepository.findLatest(stockId, interval, count);
    }
}