package com.equilytics.analysis.indicator;

import java.util.Arrays;

public final class Rsi {

    private Rsi() {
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
        Arrays.fill(result, Double.NaN);   // new arrays hold 0.0, which would look like a real RSI

        if (prices.length <= period) {
            return result;   // `period` price changes need period + 1 prices
        }

        // First averages: the plain average of the first `period` gains and of the first `period` losses.
        double gainSum = 0;
        double lossSum = 0;
        for (int i = 1; i <= period; i++) {
            double change = prices[i] - prices[i - 1];
            gainSum += Math.max(change, 0);
            lossSum += Math.max(-change, 0);
        }
        double avgGain = gainSum / period;
        double avgLoss = lossSum / period;
        result[period] = toRsi(avgGain, avgLoss);

        // After that, Wilder's smoothing: keep (period - 1) parts of the old average, add 1 part of the new move.
        for (int i = period + 1; i < prices.length; i++) {
            double change = prices[i] - prices[i - 1];
            avgGain = (avgGain * (period - 1) + Math.max(change, 0)) / period;
            avgLoss = (avgLoss * (period - 1) + Math.max(-change, 0)) / period;
            result[i] = toRsi(avgGain, avgLoss);
        }

        return result;
    }

    // RSI = 100 - 100 / (1 + RS), where RS = average gain / average loss
    private static double toRsi(double avgGain, double avgLoss) {
        if (avgLoss == 0) {
            // no losses at all: 100. No moves at all (flat prices): 50, our own rule.
            return avgGain > 0 ? 100.0 : 50.0;
        }
        double rs = avgGain / avgLoss;
        return 100.0 - 100.0 / (1.0 + rs);
    }
}