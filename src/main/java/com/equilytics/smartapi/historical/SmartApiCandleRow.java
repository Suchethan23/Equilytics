package com.equilytics.smartapi.historical;

import java.math.BigDecimal;
import java.time.Instant;

// One row of Angel One's getCandleData reply, already converted to proper types.
public record SmartApiCandleRow(Instant timestamp, BigDecimal open, BigDecimal high,
                                BigDecimal low, BigDecimal close, long volume) {
}