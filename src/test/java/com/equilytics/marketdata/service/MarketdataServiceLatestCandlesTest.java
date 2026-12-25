package com.equilytics.marketdata.service;

import com.equilytics.common.exception.StockNotFoundException;
import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.repository.InMemoryCandleRepository;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.repository.InMemoryStockRepository;
import com.equilytics.stock.service.StockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static com.equilytics.marketdata.entity.CandleInterval.ONE_DAY;
import static org.junit.jupiter.api.Assertions.*;

class MarketDataServiceLatestCandlesTest {

    private static final Instant D1 = Instant.parse("2026-12-14T18:30:00Z");
    private static final Instant D2 = Instant.parse("2026-12-15T18:30:00Z");
    private static final Instant D3 = Instant.parse("2026-12-16T18:30:00Z");

    private StockService stockService;
    private MarketDataService service;
    private Long stockId;

    @BeforeEach
    void setUp() {
        stockService = new StockService(new InMemoryStockRepository());
        service = new MarketDataService(new InMemoryCandleRepository(), stockService);
        stockId = stockService.createStock("RELIANCE", "Reliance", Stock.Exchange.NSE, null, null).getId();
    }

    private Candle candle(Instant ts, String price) {
        BigDecimal p = new BigDecimal(price);
        return new Candle(stockId, ONE_DAY, ts, p, p, p, p, 1000);
    }

    @Test
    void getLatestCandles_returnsTheNewestOnesOldestFirst() {
        service.saveCandles(stockId, ONE_DAY, List.of(candle(D2, "102"), candle(D3, "103"), candle(D1, "101")));

        List<Instant> times = service.getLatestCandles(stockId, ONE_DAY, 2).stream().map(Candle::timestamp).toList();

        assertEquals(List.of(D2, D3), times);
    }

    @Test
    void getLatestCandles_unknownStock_throwsStockNotFoundException() {
        assertThrows(StockNotFoundException.class, () -> service.getLatestCandles(99L, ONE_DAY, 5));
    }

    @Test
    void getLatestCandles_countBelowOne_throws() {
        assertThrows(IllegalArgumentException.class, () -> service.getLatestCandles(stockId, ONE_DAY, 0));
        assertThrows(IllegalArgumentException.class, () -> service.getLatestCandles(stockId, ONE_DAY, -1));
    }

    @Test
    void getLatestCandles_nullArguments_throw() {
        assertThrows(IllegalArgumentException.class, () -> service.getLatestCandles(null, ONE_DAY, 5));
        assertThrows(IllegalArgumentException.class, () -> service.getLatestCandles(stockId, null, 5));
    }

    @Test
    void getLatestCandles_inactiveStock_stillReturnsHistory() {
        service.saveCandles(stockId, ONE_DAY, List.of(candle(D1, "101")));
        stockService.deactivateStock(stockId);

        assertEquals(1, service.getLatestCandles(stockId, ONE_DAY, 5).size());
    }
}