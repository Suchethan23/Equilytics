package com.equilytics.instrument;

import com.equilytics.common.exception.DuplicateStockException;
import com.equilytics.smartapi.ScripEntry;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.service.StockService;

import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;


@Service
public class StockImporter {

    public record ImportResult(int created, int updated, int skipped, int failed) {
    }

    private enum Outcome { CREATED, UPDATED, SKIPPED }

    private final StockService stockService;

    public StockImporter(StockService stockService) {
        this.stockService = stockService;
    }

    public ImportResult importStocks(List<ScripEntry> entries) {
        int created = 0;
        int updated = 0;
        int skipped = 0;
        int failed = 0;

        for (ScripEntry entry : entries) {
            try {
                switch (importOne(entry)) {
                    case CREATED -> created++;
                    case UPDATED -> updated++;
                    case SKIPPED -> skipped++;
                }
            } catch (IllegalArgumentException e) {
                failed++;
                System.out.println("Failed to import " + entry.symbol() + ": " + e.getMessage());
            }
        }
        return new ImportResult(created, updated, skipped, failed);
    }

    private Outcome importOne(ScripEntry entry) {
        try {
            // "name" is the clean ticker (RELIANCE); "symbol" is RELIANCE-EQ.
            stockService.createStock(entry.name(), entry.name(), Stock.Exchange.NSE,
                    null, null, entry.token());
            return Outcome.CREATED;
        } catch (DuplicateStockException e) {
            Stock existing = stockService.getStockBySymbolAndExchange(
                    entry.name(), Stock.Exchange.NSE);
            if (Objects.equals(existing.getSymbolToken(), entry.token())) {
                return Outcome.SKIPPED;
            }
            stockService.updateSymbolToken(existing.getId(), entry.token());
            return Outcome.UPDATED;
        }
    }
}