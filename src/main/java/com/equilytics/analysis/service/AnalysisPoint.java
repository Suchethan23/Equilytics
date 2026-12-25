package com.equilytics.analysis.service;

import com.equilytics.analysis.strategy.Signal;

import java.math.BigDecimal;
import java.time.Instant;

// One candle together with every indicator value for it.
// An indicator value is null where it is not defined yet (JSON cannot carry NaN).
// supertrendDirection: 1 = uptrend, -1 = downtrend, null = not defined yet.
public record AnalysisPoint(Instant timestamp,
                            BigDecimal open, BigDecimal high, BigDecimal low, BigDecimal close, long volume,
                            Double sma, Double ema, Double rsi,
                            Double macd, Double macdSignal, Double macdHistogram,
                            Double supertrend, Integer supertrendDirection, Signal supertrendSignal) {
}