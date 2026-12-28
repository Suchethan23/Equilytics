package com.equilytics.stock.dto;

public record UpdateStockRequest(
        String companyName,
        String sector,
        String isin,
        Boolean active
) {
}