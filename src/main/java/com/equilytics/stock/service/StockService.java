package com.equilytics.stock.service;

import com.equilytics.common.exception.DuplicateStockException;
import com.equilytics.common.exception.StockNotFoundException;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.repository.StockRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class StockService {

    private static final String ISIN_PATTERN =
            "[A-Z]{2}[A-Z0-9]{9}[0-9]";

    private final StockRepository stockRepository;

    public StockService(StockRepository stockRepository) {
        this.stockRepository = stockRepository;
    }

    public Stock createStock(
            String symbol,
            String companyName,
            Stock.Exchange exchange,
            String isin,
            String sector) {

        return createStock(
                symbol, companyName, exchange,
                isin, sector, null);
    }

    public Stock createStock(
            String symbol,
            String companyName,
            Stock.Exchange exchange,
            String isin,
            String sector,
            String symbolToken) {

        if (symbol == null || symbol.isBlank()) {
            throw new IllegalArgumentException(
                    "Symbol must not be blank");
        }

        validateCompanyName(companyName);

        if (exchange == null) {
            throw new IllegalArgumentException(
                    "Exchange must not be null");
        }

        validateIsin(isin);
        validateSymbolToken(symbolToken);

        String normalizedSymbol = normalizeSymbol(symbol);

        if (stockRepository.existsBySymbolAndExchange(
                normalizedSymbol, exchange)) {

            throw new DuplicateStockException(
                    normalizedSymbol, exchange);
        }

        Stock stock = new Stock(
                normalizedSymbol,
                companyName.trim(),
                exchange,
                isin,
                sector);

        stock.setSymbolToken(
                symbolToken == null ? null : symbolToken.trim());

        return stockRepository.save(stock);
    }

    public Stock getStockById(Long id) {
        return stockRepository.findById(id)
                .orElseThrow(() ->
                        new StockNotFoundException(id));
    }

    public Stock getStockBySymbolAndExchange(
            String symbol, Stock.Exchange exchange) {

        if (symbol == null || symbol.isBlank()) {
            throw new IllegalArgumentException(
                    "Symbol must not be blank");
        }

        String normalizedSymbol = normalizeSymbol(symbol);

        return stockRepository
                .findBySymbolAndExchange(normalizedSymbol, exchange)
                .orElseThrow(() ->
                        new StockNotFoundException(
                                normalizedSymbol, exchange));
    }

    public List<Stock> getAllStocks(
            Stock.Exchange exchange, Boolean active) {

        return stockRepository.findAll().stream()
                .filter(s -> exchange == null
                        || s.getExchange() == exchange)
                .filter(s -> active == null
                        || s.isActive() == active)
                .toList();
    }

    public Stock updateStock(
            Long id,
            String companyName,
            String sector,
            String isin,
            boolean active) {

        validateCompanyName(companyName);
        validateIsin(isin);

        Stock stock = getStockById(id);

        stock.setCompanyName(companyName.trim());
        stock.setSector(sector);
        stock.setIsin(isin);
        stock.setActive(active);

        return stockRepository.save(stock);
    }

    public void deactivateStock(Long id) {
        Stock stock = getStockById(id);
        stock.setActive(false);
        stockRepository.save(stock);
    }

    private String normalizeSymbol(String symbol) {
        return symbol.trim().toUpperCase();
    }

    private void validateCompanyName(String companyName) {
        if (companyName == null || companyName.isBlank()) {
            throw new IllegalArgumentException(
                    "Company name must not be blank");
        }
    }

    private void validateIsin(String isin) {
        if (isin != null && !isin.matches(ISIN_PATTERN)) {
            throw new IllegalArgumentException(
                    "Invalid ISIN format: " + isin);
        }
    }

    public Stock updateSymbolToken(
            Long id, String symbolToken) {

        if (symbolToken == null) {
            throw new IllegalArgumentException(
                    "Symbol token must not be null");
        }

        validateSymbolToken(symbolToken);

        Stock stock = getStockById(id);
        stock.setSymbolToken(symbolToken.trim());

        return stockRepository.save(stock);
    }

    private void validateSymbolToken(String symbolToken) {
        if (symbolToken != null && symbolToken.isBlank()) {
            throw new IllegalArgumentException(
                    "Symbol token must not be blank");
        }
    }
}