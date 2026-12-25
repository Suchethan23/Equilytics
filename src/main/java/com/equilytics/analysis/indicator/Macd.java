package com.equilytics.analysis.indicator;

public final class Macd {

    private Macd() {
    }

    public static MacdResult calculate(double[] prices, int fastPeriod, int slowPeriod, int signalPeriod) {
        if (prices == null) {
            throw new IllegalArgumentException("prices must not be null");
        }
        if (fastPeriod < 1 || slowPeriod < 1 || signalPeriod < 1) {
            throw new IllegalArgumentException("all periods must be at least 1");
        }
        if (fastPeriod >= slowPeriod) {
            throw new IllegalArgumentException("fastPeriod must be smaller than slowPeriod");
        }
        for (double price : prices) {
            if (Double.isNaN(price) || Double.isInfinite(price)) {
                throw new IllegalArgumentException("prices must be finite numbers");
            }
        }

        double[] fast = Ema.calculate(prices, fastPeriod);
        double[] slow = Ema.calculate(prices, slowPeriod);

        // MACD line = fast EMA - slow EMA. The slow EMA starts later, and NaN minus anything is NaN,
        // so the warm-up positions stay NaN without any extra check.
        double[] macd = new double[prices.length];
        for (int i = 0; i < prices.length; i++) {
            macd[i] = fast[i] - slow[i];
        }

        // Signal line = an EMA of the MACD line. Ema skips the leading NaNs by itself.
        double[] signal = Ema.calculate(macd, signalPeriod);

        // Histogram = the gap between the two lines (NaN wherever the signal line is not defined yet).
        double[] histogram = new double[prices.length];
        for (int i = 0; i < prices.length; i++) {
            histogram[i] = macd[i] - signal[i];
        }

        return new MacdResult(macd, signal, histogram);
    }
}