package com.equilytics.instrument;

import com.equilytics.smartapi.ScripEntry;
import com.equilytics.smartapi.ScripMasterReader;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.repository.InMemoryStockRepository;
import com.equilytics.stock.service.StockService;

import java.nio.file.Path;
import java.util.List;

public class StockLoadApp {

    public static void main(String[] args) {
        StockService service = new StockService(new InMemoryStockRepository());

        List<ScripEntry> entries = new ScripMasterReader()
                .readNseEquities(Path.of("data/OpenAPIScripMaster.json"));
        System.out.println("NSE equities in file: " + entries.size());

        StockImporter importer = new StockImporter(service);

        System.out.println("First run:  " + importer.importStocks(entries));
        System.out.println("Second run: " + importer.importStocks(entries));

        System.out.println("Stocks stored: " + service.getAllStocks(null, null).size());

        for (String symbol : List.of("RELIANCE", "TCS", "INFY")) {
            System.out.println(service.getStockBySymbolAndExchange(symbol, Stock.Exchange.NSE));
        }

        List<Stock> energyStocks = service.getAllStocks(Stock.Exchange.NSE, true);
        for(int i=0;i<energyStocks.size();i++) {
            System.out.println(energyStocks.get(i));
        }

    }
}