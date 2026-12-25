package com.equilytics.stock.service;

import com.equilytics.common.exception.DuplicateStockException;
import com.equilytics.common.exception.StockNotFoundException;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.repository.InMemoryStockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StockServiceTest {

    private StockService service;

    @BeforeEach
    void setUp() {
        service = new StockService(new InMemoryStockRepository());
    }

    // ---- create ----

    @Test
    void createStock_normalizesSymbolToUppercase() {
        Stock stock = service.createStock(" reliance ", "Reliance Industries",
                Stock.Exchange.NSE, null, "Energy");

        assertEquals("RELIANCE", stock.getSymbol());
        assertNotNull(stock.getId());
        assertTrue(stock.isActive());
    }

    @Test
    void createStock_duplicate_throwsDuplicateStockException() {
        service.createStock("RELIANCE", "Reliance", Stock.Exchange.NSE, null, null);

        assertThrows(DuplicateStockException.class, () ->
                service.createStock("reliance", "Reliance", Stock.Exchange.NSE, null, null));
    }

    @Test
    void createStock_sameSymbolOnDifferentExchange_succeeds() {
        service.createStock("RELIANCE", "Reliance", Stock.Exchange.NSE, null, null);

        Stock bse = service.createStock("RELIANCE", "Reliance", Stock.Exchange.BSE, null, null);

        assertEquals(Stock.Exchange.BSE, bse.getExchange());
        assertEquals(2, service.getAllStocks(null, null).size());
    }

    @Test
    void createStock_blankSymbol_throwsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () ->
                service.createStock("   ", "Some Co", Stock.Exchange.NSE, null, null));
    }

    @Test
    void createStock_nullExchange_throwsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () ->
                service.createStock("TCS", "Tata Consultancy", null, null, null));
    }

    @Test
    void createStock_invalidIsin_throwsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () ->
                service.createStock("TCS", "Tata Consultancy", Stock.Exchange.NSE, "ABC", null));
    }

    @Test
    void createStock_validIsin_isAccepted() {
        Stock stock = service.createStock("RELIANCE", "Reliance", Stock.Exchange.NSE,
                "INE002A01018", null);

        assertEquals("INE002A01018", stock.getIsin());
    }

    // ---- get ----

    @Test
    void getStockById_missing_throwsStockNotFoundException() {
        assertThrows(StockNotFoundException.class, () -> service.getStockById(99L));
    }

    @Test
    void getStockBySymbolAndExchange_lowercaseSymbol_findsStock() {
        service.createStock("RELIANCE", "Reliance", Stock.Exchange.NSE, null, null);

        Stock found = service.getStockBySymbolAndExchange("reliance", Stock.Exchange.NSE);

        assertEquals("RELIANCE", found.getSymbol());
    }

    // ---- list ----

    @Test
    void getAllStocks_filterByExchange_returnsOnlyThatExchange() {
        service.createStock("RELIANCE", "Reliance", Stock.Exchange.NSE, null, null);
        service.createStock("RELIANCE", "Reliance", Stock.Exchange.BSE, null, null);

        List<Stock> result = service.getAllStocks(Stock.Exchange.NSE, null);

        assertEquals(1, result.size());
        assertEquals(Stock.Exchange.NSE, result.get(0).getExchange());
    }

    @Test
    void getAllStocks_filterInactive_returnsOnlyInactive() {
        Stock tcs = service.createStock("TCS", "Tata Consultancy", Stock.Exchange.NSE, null, null);
        service.createStock("INFY", "Infosys", Stock.Exchange.NSE, null, null);
        service.deactivateStock(tcs.getId());

        List<Stock> result = service.getAllStocks(null, false);

        assertEquals(1, result.size());
        assertEquals("TCS", result.get(0).getSymbol());
    }

    // ---- update ----

    @Test
    void updateStock_changesEditableFields_keepsIdentity() {
        Stock stock = service.createStock("TCS", "Tata Consultancy", Stock.Exchange.NSE, null, "IT");

        Stock updated = service.updateStock(stock.getId(), "Tata Consultancy Services",
                "Technology", "INE467B01029", true);

        assertEquals("Tata Consultancy Services", updated.getCompanyName());
        assertEquals("Technology", updated.getSector());
        assertEquals("INE467B01029", updated.getIsin());
        assertEquals("TCS", updated.getSymbol());
        assertEquals(Stock.Exchange.NSE, updated.getExchange());
    }

    @Test
    void updateStock_missingId_throwsStockNotFoundException() {
        assertThrows(StockNotFoundException.class, () ->
                service.updateStock(99L, "Name", "Sector", null, true));
    }

    // ---- deactivate ----

    @Test
    void deactivateStock_setsActiveFalse_andIsSafeToRepeat() {
        Stock stock = service.createStock("TCS", "Tata Consultancy", Stock.Exchange.NSE, null, null);

        service.deactivateStock(stock.getId());
        service.deactivateStock(stock.getId());   // second call must not throw

        assertFalse(service.getStockById(stock.getId()).isActive());
    }

    @Test
    void deactivateStock_missingId_throwsStockNotFoundException() {
        assertThrows(StockNotFoundException.class, () -> service.deactivateStock(99L));
    }
}