package com.equilytics.stock.controller;

import com.equilytics.stock.dto.CreateStockRequest;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.repository.InMemoryStockRepository;
import com.equilytics.stock.service.StockService;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class StockIdentityMutationTest {
    @Test void manualTokenRemapAndReuseAreRejected() {
        var service = new StockService(new InMemoryStockRepository());
        var controller = new StockController(service);
        var stock = service.createStock("OLD","Old",Stock.Exchange.NSE,null,null,"100");
        assertEquals(stock,controller.updateSymbolToken(stock.getId(),new StockController.UpdateSymbolTokenRequest("100")));
        assertEquals(409,assertThrows(ResponseStatusException.class,()->controller.updateSymbolToken(stock.getId(),new StockController.UpdateSymbolTokenRequest("101"))).getStatusCode().value());
        assertEquals(409,assertThrows(ResponseStatusException.class,()->controller.createStock(new CreateStockRequest("NEW","New",Stock.Exchange.NSE,null,null,"100"))).getStatusCode().value());
        assertEquals("100",service.getStockById(stock.getId()).getSymbolToken());
        assertEquals(1,service.getAllStocks(null,null).size());
    }
}
