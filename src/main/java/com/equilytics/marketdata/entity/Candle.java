package com.equilytics.marketdata.entity;

import java.math.BigDecimal;
import java.time.Instant;

public record Candle(
        Long stockId,
        CandleInterval interval,
        Instant timestamp,        // start of the bar, in UTC
        BigDecimal open,
        BigDecimal high,
        BigDecimal low,
        BigDecimal close,
        long volume) {

    public Candle {
        requireNonNull(stockId, "stockId");
        requireNonNull(interval, "interval");
        requireNonNull(timestamp, "timestamp");
        requireNonNull(open, "open");
        requireNonNull(high, "high");
        requireNonNull(low, "low");
        requireNonNull(close, "close");

        if (open.signum() <= 0 || high.signum() <= 0
                || low.signum() <= 0 || close.signum() <= 0) {
            throw new IllegalArgumentException("Prices must be positive");
        }
        if (volume < 0) {
            throw new IllegalArgumentException("Volume must not be negative");
        }
        if (high.compareTo(low) < 0
                || high.compareTo(open) < 0
                || high.compareTo(close) < 0) {
            throw new IllegalArgumentException("High must be the highest price of the bar");
        }
        if (low.compareTo(open) > 0 || low.compareTo(close) > 0) {
            throw new IllegalArgumentException("Low must be the lowest price of the bar");
        }
    }

    private static void requireNonNull(Object value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + " must not be null");
        }
    }
}

