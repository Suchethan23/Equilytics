package com.equilytics.stock.repository;

import com.equilytics.stock.entity.Stock;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile("!test")
public class JpaStockRepositoryAdapter
        implements StockRepository {

    private final JpaStockRepository jpaRepository;

    public JpaStockRepositoryAdapter(
            JpaStockRepository jpaRepository) {

        this.jpaRepository = jpaRepository;
    }

    @Override
    public Stock save(Stock stock) {
        return jpaRepository.save(stock);
    }

    @Override
    public Optional<Stock> findById(Long id) {
        return jpaRepository.findById(id);
    }

    @Override
    public Optional<Stock> findBySymbolAndExchange(
            String symbol,
            Stock.Exchange exchange) {

        return jpaRepository.findBySymbolAndExchange(
                symbol, exchange
        );
    }

    @Override
    public List<Stock> findAll() {
        return jpaRepository.findAll();
    }

    @Override
    public boolean existsById(Long id) {
        return jpaRepository.existsById(id);
    }

    @Override
    public boolean existsBySymbolAndExchange(
            String symbol,
            Stock.Exchange exchange) {

        return jpaRepository.existsBySymbolAndExchange(
                symbol, exchange
        );
    }

    @Override
    public void deleteById(Long id) {
        jpaRepository.deleteById(id);
    }
}