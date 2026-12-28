package com.equilytics.stock.repository;


import com.equilytics.stock.entity.Stock;
import org.springframework.stereotype.Repository;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.context.annotation.Profile;


@Repository
@Profile("test")
public class InMemoryStockRepository implements StockRepository {

    private final Map<Long, Stock> store =
            new ConcurrentHashMap<>();

    private final AtomicLong idGenerator =
            new AtomicLong(1);

    @Override
    public Stock save(Stock stock) {
        if (stock.getId() == null) {
            stock.setId(idGenerator.getAndIncrement());
        }

        store.put(stock.getId(), stock);
        return stock;
    }

    @Override
    public Optional<Stock> findById(Long id) {
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public Optional<Stock> findBySymbolAndExchange(
            String symbol, Stock.Exchange exchange) {

        return store.values().stream()
                .filter(s -> s.getSymbol().equalsIgnoreCase(symbol)
                        && s.getExchange() == exchange)
                .findFirst();
    }

    @Override
    public List<Stock> findAll() {
        return new ArrayList<>(store.values());
    }

    @Override
    public boolean existsById(Long id) {
        return findById(id).isPresent();
    }

    @Override
    public boolean existsBySymbolAndExchange(
            String symbol, Stock.Exchange exchange) {

        return findBySymbolAndExchange(symbol, exchange)
                .isPresent();
    }

    @Override
    public void deleteById(Long id) {
        store.remove(id);
    }
}