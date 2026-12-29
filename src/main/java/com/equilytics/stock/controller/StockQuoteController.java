package com.equilytics.stock.controller;

import com.equilytics.smartapi.quote.SmartApiQuote;
import com.equilytics.smartapi.quote.SmartApiQuoteClient;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.service.StockService;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/stocks/{stockId}/quote")
@ConditionalOnProperty(
        prefix = "smartapi",
        name = "enabled",
        havingValue = "true"
)
public class StockQuoteController {

    private final StockService stockService;
    private final SmartApiQuoteClient quoteClient;
    private final java.util.function.Consumer<Stock> identityCheck;

    public StockQuoteController(
            StockService stockService,
            SmartApiQuoteClient quoteClient) {

        this(stockService,quoteClient,stock -> {});
    }

    @org.springframework.beans.factory.annotation.Autowired
    public StockQuoteController(StockService stockService, SmartApiQuoteClient quoteClient,
            org.springframework.beans.factory.ObjectProvider<com.equilytics.marketdata.jobs.InstrumentIdentityGuard> identityGuard) {
        this(stockService,quoteClient,stock -> identityGuard.ifAvailable(guard -> guard.requireVerified(stock)));
    }

    private StockQuoteController(StockService stockService, SmartApiQuoteClient quoteClient,
                                 java.util.function.Consumer<Stock> identityCheck) {
        this.stockService = stockService;
        this.quoteClient = quoteClient;
        this.identityCheck = identityCheck;
    }

    @GetMapping
    public SmartApiQuote getQuote(
            @PathVariable Long stockId) {

        Stock stock = stockService.getStockById(stockId);

        if (!stock.isActive()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Stock is inactive: " + stock.getSymbol()
            );
        }

        String symbolToken = stock.getSymbolToken();

        if (symbolToken == null || symbolToken.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Stock has no SmartAPI symbol token"
            );
        }

        identityCheck.accept(stock);
        return quoteClient.getQuote(
                stock.getExchange().name(),
                symbolToken
        );
    }
}