package com.equilytics.instrument;

import com.equilytics.smartapi.ScripEntry;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.repository.InMemoryStockRepository;
import com.equilytics.stock.service.StockService;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class StockImporterTest {
    private final StockService stocks = new StockService(new InMemoryStockRepository());
    private final StockImporter importer = new StockImporter(stocks);
    private static ScripEntry entry(String symbol, String token) { return new ScripEntry(token, symbol+"-EQ", symbol, "", "NSE"); }

    @Test void bootstrapAndMatchingRepeat() {
        var rows = List.of(entry("OLD","100"),entry("SECOND","200"));
        assertEquals(2, importer.importStocks(rows).created());
        assertEquals(new StockImporter.ImportResult(0,0,2,0), importer.importStocks(rows));
    }
    @Test void establishedMasterCannotBeChangedByLocalFile() {
        importer.importStocks(List.of(entry("OLD","100")));
        long id = stocks.getStockBySymbolAndExchange("OLD", Stock.Exchange.NSE).getId();
        assertEquals(new StockImporter.ImportResult(0,0,0,3), importer.importStocks(List.of(
                entry("OLD","101"),entry("RENAMED","100"),entry("NEW","200"))));
        assertEquals("100",stocks.getStockById(id).getSymbolToken());
        assertEquals(1,stocks.getAllStocks(null,null).size());
    }
    @Test void auditedAdditionsRejectExistingTokenAndPreserveExistingStock() {
        importer.importStocks(List.of(entry("OLD","100")));
        assertEquals(new StockImporter.ImportResult(1,0,0,2), importer.importNewStocks(List.of(
                entry("OLD","101"),entry("RENAMED","100"),entry("NEW","200"))));
        assertEquals("100",stocks.getStockBySymbolAndExchange("OLD",Stock.Exchange.NSE).getSymbolToken());
    }
    @Test void invalidBatchFailsBeforeAnyWrite() {
        assertThrows(IllegalArgumentException.class, () -> importer.importStocks(List.of(entry("FIRST","100"),entry("SECOND","100"))));
        assertThrows(IllegalArgumentException.class, () -> importer.importStocks(List.of(entry("FIRST","100"),new ScripEntry("200","SECOND-EQ","SECOND","","BSE"))));
        assertTrue(stocks.getAllStocks(null,null).isEmpty());
    }
}
