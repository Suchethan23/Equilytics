package com.equilytics.stock.dto;

import com.equilytics.stock.entity.Stock;

public record CreateStockRequest(
        String symbol,
        String companyName,
        Stock.Exchange exchange,
        String isin,
        String sector,
        String symbolToken
) {
}