package com.equilytics.common.exception;

import com.equilytics.stock.entity.Stock;

public class DuplicateStockException extends RuntimeException {

    public DuplicateStockException(String message) {
        super(message);
    }

    public DuplicateStockException(String symbol, Stock.Exchange exchange) {
        super("Stock already exists: " + symbol + " on " + exchange);
    }
}