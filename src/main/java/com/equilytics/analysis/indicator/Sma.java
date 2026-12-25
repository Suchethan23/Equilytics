package com.equilytics.analysis.indicator;

import java.util.Arrays;

public final class Sma {

    private Sma() {
    }

    public static double[] calculate(double[] prices, int period) {
        if (prices == null) {
            throw new IllegalArgumentException("prices must not be null");
        }
        if (period < 1) {
            throw new IllegalArgumentException("period must be at least 1");
        }
        for (double price : prices) {
            if (Double.isNaN(price) || Double.isInfinite(price)) {
                throw new IllegalArgumentException("prices must be finite numbers");
            }
        }

        double[] result = new double[prices.length];
        Arrays.fill(result, Double.NaN);   // new arrays hold 0.0, which would look like a real average

        // sum[i] = prices[0] + prices[1] + ... + prices[i]
        double[] sum = new double[prices.length];
        for (int i = 0; i < prices.length; i++) {
            double before = (i == 0) ? 0 : sum[i - 1];   // nothing comes before the first price
            sum[i] = before + prices[i];
        }

        // The window ending at i = everything up to i, minus everything before the window starts.
        for (int i = period - 1; i < prices.length; i++) {
            double before = (i >= period) ? sum[i - period] : 0;   // the first window has nothing before it
            result[i] = (sum[i] - before) / period;
        }

        return result;
    }
}