package com.equilytics.instrument;

import com.equilytics.common.exception.DuplicateStockException;
import com.equilytics.smartapi.ScripEntry;
import com.equilytics.smartapi.ScripIdentityValidator;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.service.StockService;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class StockImporter {
    public record ImportResult(int created, int updated, int skipped, int failed) {}
    private final StockService stockService;

    public StockImporter(StockService stockService) { this.stockService = stockService; }

    /** Legacy local import is bootstrap-only. A stale file must not extend or remap an established master. */
    public synchronized ImportResult importStocks(List<ScripEntry> entries) {
        ScripIdentityValidator.validate(entries);
        List<Stock> existing = stockService.getAllStocks(Stock.Exchange.NSE, null);
        if (existing.isEmpty()) return importNewStocks(entries);
        Map<String, Stock> bySymbol = new HashMap<>();
        Map<String, Integer> tokenCounts = new HashMap<>();
        for (Stock stock : existing) {
            bySymbol.put(stock.getSymbol(), stock);
            if (stock.getSymbolToken() != null) tokenCounts.merge(stock.getSymbolToken(), 1, Integer::sum);
        }
        int skipped = 0;
        for (ScripEntry entry : entries) {
            Stock stock = bySymbol.get(entry.name());
            if (stock != null && stock.isActive() && Objects.equals(stock.getSymbolToken(), entry.token())
                    && tokenCounts.getOrDefault(entry.token(), 0) == 1) skipped++;
        }
        return new ImportResult(0, 0, skipped, entries.size() - skipped);
    }

    /** Called by the validated snapshot reconciliation plan; never overwrite or reuse a token. */
    public synchronized ImportResult importNewStocks(List<ScripEntry> entries) {
        ScripIdentityValidator.validate(entries);
        Map<String, Stock> bySymbol = new HashMap<>();
        Set<String> tokens = new HashSet<>();
        for (Stock stock : stockService.getAllStocks(Stock.Exchange.NSE, null)) {
            bySymbol.put(stock.getSymbol(), stock);
            if (stock.getSymbolToken() != null) tokens.add(stock.getSymbolToken());
        }
        int created = 0, skipped = 0, failed = 0;
        for (ScripEntry entry : entries) {
            Stock existing = bySymbol.get(entry.name());
            if (existing != null) {
                if (existing.isActive() && Objects.equals(existing.getSymbolToken(), entry.token())) skipped++;
                else failed++;
                continue;
            }
            if (tokens.contains(entry.token())) { failed++; continue; }
            try {
                Stock stock = stockService.createStock(entry.name(), entry.name(), Stock.Exchange.NSE, null, null, entry.token());
                bySymbol.put(entry.name(), stock);
                tokens.add(entry.token());
                created++;
            } catch (DuplicateStockException | IllegalArgumentException ex) { failed++; }
        }
        return new ImportResult(created, 0, skipped, failed);
    }

}
