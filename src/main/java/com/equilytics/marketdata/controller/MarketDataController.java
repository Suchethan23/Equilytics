package com.equilytics.marketdata.controller;

import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.marketdata.service.MarketDataService;

import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/stocks/{stockId}/candles")
public class MarketDataController {

    private final MarketDataService marketDataService;

    public MarketDataController(
            MarketDataService marketDataService) {

        this.marketDataService = marketDataService;
    }

    @GetMapping
    public List<Candle> getCandles(
            @PathVariable Long stockId,
            @RequestParam CandleInterval interval,
            @RequestParam Instant from,
            @RequestParam Instant to) {

        return marketDataService.getCandles(
                stockId,
                interval,
                from,
                to
        );
    }

    @GetMapping("/latest")
    public List<Candle> getLatestCandles(
            @PathVariable Long stockId,
            @RequestParam CandleInterval interval,
            @RequestParam(defaultValue = "100") int count) {

        return marketDataService.getLatestCandles(
                stockId,
                interval,
                count
        );
    }

    @GetMapping("/latest-time")
    public LatestCandleResponse getLatestCandleTime(
            @PathVariable Long stockId,
            @RequestParam CandleInterval interval) {

        Instant timestamp = marketDataService
                .getLatestCandleTime(stockId, interval)
                .orElse(null);

        return new LatestCandleResponse(
                stockId,
                interval,
                timestamp
        );
    }

    public record LatestCandleResponse(
            Long stockId,
            CandleInterval interval,
            Instant timestamp
    ) {
    }
}