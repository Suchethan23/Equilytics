package com.equilytics.analysis.indicator;

import java.util.Arrays;

public final class Ema {

    private Ema() {
    }

    // 'values' may start with NaN (the MACD line does). From the first real number on,
    // every value must be a finite number.
    public static double[] calculate(double[] values, int period) {
        if (values == null) {
            throw new IllegalArgumentException("values must not be null");
        }
        if (period < 1) {
            throw new IllegalArgumentException("period must be at least 1");
        }

        double[] result = new double[values.length];
        Arrays.fill(result, Double.NaN);   // new arrays hold 0.0, which would look like a real value

        // The series starts at the first real number. NaN is only allowed before it.
        int first = 0;
        while (first < values.length && Double.isNaN(values[first])) {
            first++;
        }
        for (int i = first; i < values.length; i++) {
            if (Double.isNaN(values[i]) || Double.isInfinite(values[i])) {
                throw new IllegalArgumentException("values must be finite numbers once the series has started");
            }
        }

        if (values.length - first < period) {
            return result;   // not enough real numbers to calculate even one EMA
        }

        // Seed: the plain average of the first `period` real numbers.
        int seed = first + period - 1;
        double total = 0;
        for (int i = first; i <= seed; i++) {
            total += values[i];
        }
        result[seed] = total / period;

        // After the seed: blend the new value with the previous EMA.
        double k = 2.0 / (period + 1);
        for (int i = seed + 1; i < values.length; i++) {
            result[i] = values[i] * k + result[i - 1] * (1 - k);
        }

        return result;
    }
}