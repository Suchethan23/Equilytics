package com.equilytics.analysis.service;

public record AnalysisSettings(int smaPeriod, int emaPeriod, int rsiPeriod,
                               int macdFast, int macdSlow, int macdSignal,
                               int supertrendAtrPeriod, double supertrendFactor) {

    public AnalysisSettings {
        if (smaPeriod < 1 || emaPeriod < 1 || rsiPeriod < 1 || macdFast < 1 || macdSlow < 1
                || macdSignal < 1 || supertrendAtrPeriod < 1) {
            throw new IllegalArgumentException("all periods must be at least 1");
        }
        if (macdFast >= macdSlow) {
            throw new IllegalArgumentException("macdFast must be smaller than macdSlow");
        }
        if (Double.isNaN(supertrendFactor) || Double.isInfinite(supertrendFactor) || supertrendFactor <= 0) {
            throw new IllegalArgumentException("supertrendFactor must be a positive finite number");
        }
    }

    // The usual settings: SMA 20, EMA 20, RSI 14, MACD 12/26/9, Supertrend 10 / 3.0 (TradingView's defaults).
    public static AnalysisSettings defaults() {
        return new AnalysisSettings(20, 20, 14, 12, 26, 9, 10, 3.0);
    }

    // The longest stretch of history any indicator needs before its first value.
    // Package-private: only AnalysisService uses it.
    int longestPeriod() {
        return Math.max(Math.max(smaPeriod, emaPeriod),
                Math.max(Math.max(rsiPeriod, macdSlow + macdSignal), supertrendAtrPeriod));
    }
}