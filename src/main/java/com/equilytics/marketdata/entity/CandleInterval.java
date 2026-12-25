package com.equilytics.marketdata.entity;

import java.time.Duration;

public enum CandleInterval {
    ONE_MINUTE(Duration.ofMinutes(1)),
    THREE_MINUTE(Duration.ofMinutes(3)),
    FIVE_MINUTE(Duration.ofMinutes(5)),
    TEN_MINUTE(Duration.ofMinutes(10)),
    FIFTEEN_MINUTE(Duration.ofMinutes(15)),
    THIRTY_MINUTE(Duration.ofMinutes(30)),
    ONE_HOUR(Duration.ofHours(1)),
    ONE_DAY(Duration.ofDays(1));

    private final Duration duration;

    CandleInterval(Duration duration) {
        this.duration = duration;
    }

    // How long one candle of this interval lasts.
    public Duration duration() {
        return duration;
    }
}