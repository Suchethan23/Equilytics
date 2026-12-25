package com.equilytics.analysis.indicator;

import java.util.Arrays;

public final class Atr {

    private Atr() {
    }

    public static double[] calculate(double[] high, double[] low, double[] close, int period) {
        validate(high, low, close, period);

        double[] result = new double[high.length];
        Arrays.fill(result, Double.NaN);   // new arrays hold 0.0, which would look like a real ATR

        if (high.length < period) {
            return result;   // not enough bars to calculate even one ATR
        }

        double[] trueRange = trueRange(high, low, close);

        // Seed: the plain average of the first `period` true ranges (bar 0 included).
        double sum = 0;
        for (int i = 0; i < period; i++) {
            sum += trueRange[i];
        }
        result[period - 1] = sum / period;

        // After that, Wilder's smoothing, the same idea as in Rsi.
        for (int i = period; i < high.length; i++) {
            result[i] = (result[i - 1] * (period - 1) + trueRange[i]) / period;
        }

        return result;
    }

    // How far a bar moved, counting any gap from the previous close.
    private static double[] trueRange(double[] high, double[] low, double[] close) {
        double[] trueRange = new double[high.length];
        for (int i = 0; i < high.length; i++) {
            if (i == 0) {
                trueRange[i] = high[i] - low[i];   // no previous close yet
            } else {
                trueRange[i] = Math.max(high[i] - low[i],
                        Math.max(Math.abs(high[i] - close[i - 1]), Math.abs(low[i] - close[i - 1])));
            }
        }
        return trueRange;
    }

    private static void validate(double[] high, double[] low, double[] close, int period) {
        if (high == null || low == null || close == null) {
            throw new IllegalArgumentException("high, low and close must not be null");
        }
        if (high.length != low.length || high.length != close.length) {
            throw new IllegalArgumentException("high, low and close must have the same length");
        }
        if (period < 1) {
            throw new IllegalArgumentException("period must be at least 1");
        }
        for (int i = 0; i < high.length; i++) {
            if (!Double.isFinite(high[i]) || !Double.isFinite(low[i]) || !Double.isFinite(close[i])) {
                throw new IllegalArgumentException("prices must be finite numbers (bar " + i + ")");
            }
            if (high[i] < low[i]) {
                throw new IllegalArgumentException("high must not be below low (bar " + i + ")");
            }
        }
    }
}