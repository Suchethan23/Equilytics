package com.equilytics.analysis.indicator;

import java.util.Arrays;

public final class Supertrend {

    public static final int UP = 1;
    public static final int DOWN = -1;   // 0 in SupertrendResult.direction means "not defined yet"

    private Supertrend() {
    }

    // TradingView's defaults are atrPeriod = 10 and factor = 3.0.
    public static SupertrendResult calculate(double[] high, double[] low, double[] close,
                                             int atrPeriod, double factor) {
        if (Double.isNaN(factor) || Double.isInfinite(factor) || factor <= 0) {
            throw new IllegalArgumentException("factor must be a positive finite number");
        }
        double[] atr = Atr.calculate(high, low, close, atrPeriod);   // also validates the arrays and the period

        int bars = close.length;
        double[] line = new double[bars];
        Arrays.fill(line, Double.NaN);
        int[] direction = new int[bars];   // all 0 = not defined yet

        if (bars < atrPeriod) {
            return new SupertrendResult(line, direction);
        }

        double upper = Double.NaN;   // the final upper and lower bands of the previous bar
        double lower = Double.NaN;
        int first = atrPeriod - 1;   // the first bar that has an ATR

        for (int i = first; i < bars; i++) {
            double mid = (high[i] + low[i]) / 2;
            double basicUpper = mid + factor * atr[i];
            double basicLower = mid - factor * atr[i];

            if (i == first) {
                upper = basicUpper;
                lower = basicLower;
                direction[i] = DOWN;   // TradingView starts out assuming a downtrend
            } else {
                // A band may only move in the trend's favour, unless the previous close broke through it.
                lower = (basicLower > lower || close[i - 1] < lower) ? basicLower : lower;
                upper = (basicUpper < upper || close[i - 1] > upper) ? basicUpper : upper;

                if (direction[i - 1] == DOWN) {
                    direction[i] = close[i] > upper ? UP : DOWN;
                } else {
                    direction[i] = close[i] < lower ? DOWN : UP;
                }
            }

            line[i] = direction[i] == UP ? lower : upper;
        }

        return new SupertrendResult(line, direction);
    }
}