package com.equilytics.stock.repository;

import com.equilytics.stock.entity.Stock;

import java.util.List;
import java.util.Optional;

public interface StockRepository {

    Stock save(Stock stock);

    Optional<Stock> findById(Long id);

    Optional<Stock> findBySymbolAndExchange(String symbol, Stock.Exchange exchange);

    List<Stock> findAll();

    boolean existsById(Long id);

    boolean existsBySymbolAndExchange(String symbol, Stock.Exchange exchange);

    void deleteById(Long id);
}