package com.equilytics.marketdata.controller;

import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.marketdata.service.MarketDataSyncService;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.Instant;

@RestController
@RequestMapping("/api/stocks/{stockId}/candles")
@ConditionalOnProperty(
        prefix = "smartapi",
        name = "enabled",
        havingValue = "true"
)
public class MarketDataSyncController {

    private final MarketDataSyncService syncService;

    public MarketDataSyncController(
            MarketDataSyncService syncService) {

        this.syncService = syncService;
    }

    @PostMapping("/sync")
    public SyncResponse syncStock(
            @PathVariable Long stockId,
            @RequestParam CandleInterval interval,
            @RequestParam(defaultValue = "365")
            int lookbackDays) {

        int maxLookbackDays =
                interval == CandleInterval.ONE_DAY ? 1827 : 30;

        if (lookbackDays < 1 || lookbackDays > maxLookbackDays) {
            throw new IllegalArgumentException(
                    "lookbackDays must be between 1 and "
                            + maxLookbackDays);
        }

        int candlesFetched = syncService.syncStock(
                stockId,
                interval,
                Duration.ofDays(lookbackDays)
        );

        return new SyncResponse(
                stockId,
                interval,
                candlesFetched
        );
    }

    @PostMapping("/backfill")
    public BackfillResponse backfillStock(
            @PathVariable Long stockId,
            @RequestParam CandleInterval interval,
            @RequestParam Instant from,
            @RequestParam Instant to) {

        int candlesFetched = syncService.backfillStock(
                stockId,
                interval,
                from,
                to
        );

        return new BackfillResponse(
                stockId,
                interval,
                from,
                to,
                candlesFetched
        );
    }

    public record SyncResponse(
            Long stockId,
            CandleInterval interval,
            int candlesFetched
    ) {
    }

    public record BackfillResponse(
            Long stockId,
            CandleInterval interval,
            Instant from,
            Instant to,
            int candlesFetched
    ) {
    }
}