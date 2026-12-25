package com.equilytics.testsupport;

import java.util.Random;

// Price series shared by the Supertrend tests.
public final class SupertrendFixtures {

    public record Bars(double[] high, double[] low, double[] close) {
    }

    private SupertrendFixtures() {
    }

    // 14 bars: up, down, up again. Use with ATR period 3 and factor 1.0.
    public static Bars fourteenBars() {
        double[] close = {10, 10.5, 11, 12, 13, 14, 13, 11.5, 10, 9.5, 10.5, 12, 13.5, 14};
        double[] high = new double[close.length];
        double[] low = new double[close.length];
        for (int i = 0; i < close.length; i++) {
            high[i] = close[i] + 0.5;
            low[i] = close[i] - 0.5;
        }
        return new Bars(high, low, close);
    }

    // 60 bars: up for 20, down for 20, up for 20. Every value is a multiple of 0.5,
    // so the numbers are exact. Use with TradingView's defaults: ATR period 10, factor 3.0.
    public static Bars sixtyBars() {
        int bars = 60;
        double[] high = new double[bars];
        double[] low = new double[bars];
        double[] close = new double[bars];
        for (int i = 0; i < bars; i++) {
            double c;
            if (i < 20) {
                c = 100 + 1.5 * i;
            } else if (i < 40) {
                c = 128.5 - 2.0 * (i - 19);
            } else {
                c = 88.5 + 1.5 * (i - 39);
            }
            close[i] = c;
            high[i] = c + 1 + 0.5 * (i % 3);
            low[i] = c - 1 - 0.5 * (i % 2);
        }
        return new Bars(high, low, close);
    }

    // A random walk with a fixed seed: the same data on every run.
    public static Bars randomBars(int bars, long seed) {
        Random random = new Random(seed);
        double[] high = new double[bars];
        double[] low = new double[bars];
        double[] close = new double[bars];
        double previous = 100;
        for (int i = 0; i < bars; i++) {
            double open = previous;
            double c = Math.max(5, open + random.nextDouble() * 5.2 - 2.5);
            high[i] = Math.max(open, c) + 0.1 + random.nextDouble() * 1.4;
            low[i] = Math.min(open, c) - 0.1 - random.nextDouble() * 1.4;
            close[i] = c;
            previous = c;
        }
        return new Bars(high, low, close);
    }
}