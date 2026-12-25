package com.equilytics.marketdata.entity;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class CandleTest {

    // midnight IST on 18 Dec 2026, which is 18:30 UTC the day before
    private static final Instant TS = Instant.parse("2026-12-17T18:30:00Z");

    private Candle candle(String open, String high, String low, String close, long volume) {
        return new Candle(1L, CandleInterval.ONE_DAY, TS,
                new BigDecimal(open), new BigDecimal(high),
                new BigDecimal(low), new BigDecimal(close), volume);
    }

    @Test
    void validCandle_isCreated() {
        Candle c = candle("1280.00", "1295.50", "1275.25", "1286.50", 5_400_321L);

        assertEquals(1L, c.stockId());
        assertEquals(CandleInterval.ONE_DAY, c.interval());
        assertEquals(TS, c.timestamp());
        assertEquals(0, new BigDecimal("1286.5").compareTo(c.close()));
        assertEquals(5_400_321L, c.volume());
    }

    @Test
    void zeroVolume_isAllowed() {
        assertDoesNotThrow(() -> candle("100", "110", "90", "105", 0));
    }

    @Test
    void openEqualsHighEqualsLowEqualsClose_isAllowed() {
        assertDoesNotThrow(() -> candle("100", "100", "100", "100", 10));
    }

    @Test
    void nullStockId_throws() {
        assertThrows(IllegalArgumentException.class, () ->
                new Candle(null, CandleInterval.ONE_DAY, TS,
                        new BigDecimal("100"), new BigDecimal("110"),
                        new BigDecimal("90"), new BigDecimal("105"), 10));
    }

    @Test
    void nullTimestamp_throws() {
        assertThrows(IllegalArgumentException.class, () ->
                new Candle(1L, CandleInterval.ONE_DAY, null,
                        new BigDecimal("100"), new BigDecimal("110"),
                        new BigDecimal("90"), new BigDecimal("105"), 10));
    }

    @Test
    void nullClose_throws() {
        assertThrows(IllegalArgumentException.class, () ->
                new Candle(1L, CandleInterval.ONE_DAY, TS,
                        new BigDecimal("100"), new BigDecimal("110"),
                        new BigDecimal("90"), null, 10));
    }

    @Test
    void highBelowLow_throws() {
        assertThrows(IllegalArgumentException.class, () ->
                candle("100", "90", "110", "100", 10));
    }

    @Test
    void highBelowClose_throws() {
        assertThrows(IllegalArgumentException.class, () ->
                candle("100", "105", "95", "106", 10));
    }

    @Test
    void lowAboveOpen_throws() {
        assertThrows(IllegalArgumentException.class, () ->
                candle("94", "110", "95", "100", 10));
    }

    @Test
    void zeroPrice_throws() {
        assertThrows(IllegalArgumentException.class, () ->
                candle("0", "110", "90", "105", 10));
    }

    @Test
    void negativeVolume_throws() {
        assertThrows(IllegalArgumentException.class, () ->
                candle("100", "110", "90", "105", -1));
    }
}