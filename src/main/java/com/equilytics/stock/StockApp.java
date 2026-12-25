package com.equilytics.stock;

import com.equilytics.common.exception.DuplicateStockException;
import com.equilytics.common.exception.StockNotFoundException;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.repository.InMemoryStockRepository;
import com.equilytics.stock.repository.StockRepository;
import com.equilytics.stock.service.StockService;

public class StockApp {

    public static void main(String[] args) {
        StockRepository stockRepository = new InMemoryStockRepository();
        StockService stockService = new StockService(stockRepository);

        try {
            Stock stock1 = stockService.createStock("RELIANCE", "Reliance Ltd", Stock.Exchange.NSE, null, null);
            System.out.println("Created stock: " + stock1);

            Stock stock2 = stockService.createStock("RELIANCE", "Reliance", Stock.Exchange.BSE, null, null);
            System.out.println("Created stock: " + stock2);

            // Attempt to create a duplicate stock
            stockService.createStock("RELIANCE", "Reliance Ltd", Stock.Exchange.NSE, null, null);
        } catch (DuplicateStockException e) {
            System.err.println(e.getMessage());
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
        }

        try {
            Stock retrievedStock = stockService.getStockBySymbolAndExchange("RELIANCE", Stock.Exchange.NSE);
            System.out.println("Retrieved stock: " + retrievedStock);
        } catch (StockNotFoundException e) {
            System.err.println(e.getMessage());
        }
    }

}
