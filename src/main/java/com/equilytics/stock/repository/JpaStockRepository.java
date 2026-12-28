package com.equilytics.stock.repository;

import com.equilytics.stock.entity.Stock;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface JpaStockRepository
        extends JpaRepository<Stock, Long> {

    Optional<Stock> findBySymbolAndExchange(
            String symbol,
            Stock.Exchange exchange
    );

    boolean existsBySymbolAndExchange(
            String symbol,
            Stock.Exchange exchange
    );
}