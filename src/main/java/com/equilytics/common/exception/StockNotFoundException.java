package com.equilytics.common.exception;

import com.equilytics.stock.entity.Stock;

public class StockNotFoundException extends RuntimeException {

    public StockNotFoundException(String message) {
        super(message);
    }

    public StockNotFoundException(Long id) {
        super("Stock not found with id: " + id);
    }

    public StockNotFoundException(String symbol, Stock.Exchange exchange) {
        super("Stock not found: " + symbol + " on " + exchange);
    }
}