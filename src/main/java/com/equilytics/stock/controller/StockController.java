package com.equilytics.stock.controller;

import com.equilytics.stock.dto.CreateStockRequest;
import com.equilytics.stock.dto.UpdateStockRequest;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.service.StockService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.Objects;

import java.util.List;

@RestController
@RequestMapping("/api/stocks")
public class StockController {

    private final StockService stockService;

    public StockController(StockService stockService) {
        this.stockService = stockService;
    }

    @PostMapping
    public ResponseEntity<Stock> createStock(
            @RequestBody CreateStockRequest request) {

        String token = request.symbolToken();
        if (token != null && !token.isBlank() && request.exchange() != null &&
                stockService.getAllStocks(request.exchange(), null).stream()
                        .anyMatch(s -> token.trim().equals(s.getSymbolToken()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Provider token already belongs to an existing instrument");
        }
        Stock stock = stockService.createStock(
                request.symbol(),
                request.companyName(),
                request.exchange(),
                request.isin(),
                request.sector(),
                request.symbolToken()
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(stock);
    }

    @GetMapping
    public List<Stock> getAllStocks(
            @RequestParam(required = false)
            Stock.Exchange exchange,

            @RequestParam(required = false)
            Boolean active) {

        return stockService.getAllStocks(exchange, active);
    }

    @GetMapping("/{id}")
    public Stock getStockById(@PathVariable Long id) {

        return stockService.getStockById(id);
    }

    @GetMapping("/search")
    public Stock getStockBySymbolAndExchange(
            @RequestParam String symbol,
            @RequestParam Stock.Exchange exchange) {

        return stockService.getStockBySymbolAndExchange(
                symbol, exchange);
    }

    @PutMapping("/{id}")
    public Stock updateStock(
            @PathVariable Long id,
            @RequestBody UpdateStockRequest request) {

        if (request.active() == null) {
            throw new IllegalArgumentException(
                    "Active status must not be null");
        }

        return stockService.updateStock(
                id,
                request.companyName(),
                request.sector(),
                request.isin(),
                request.active()
        );
    }

    @PatchMapping("/{id}/token")
    public Stock updateSymbolToken(
            @PathVariable Long id,
            @RequestBody UpdateSymbolTokenRequest request) {

        Stock stock = stockService.getStockById(id);
        String token = request.symbolToken();
        if (token == null || token.isBlank()) throw new IllegalArgumentException("Symbol token must not be blank");
        if (!Objects.equals(stock.getSymbolToken(), token.trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Token changes require verified identity reconciliation");
        }
        return stock;
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivateStock(@PathVariable Long id) {

        stockService.deactivateStock(id);
    }

    public record UpdateSymbolTokenRequest(
            String symbolToken
    ) {
    }
}