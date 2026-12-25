package com.equilytics.analysis.indicator;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class EmaTest {

    private static final double NaN = Double.NaN;

    @Test
    void calculate_referenceVector_period3() {
        double[] result = Ema.calculate(new double[]{10, 11, 12, 11, 13, 14}, 3);

        assertArrayEquals(new double[]{NaN, NaN, 11, 11, 12, 13}, result, 1e-9);
    }

    @Test
    void calculate_mixedSeries_period2() {
        double[] result = Ema.calculate(new double[]{1, 2, 4, 3, 5, 6, 5, 7}, 2);

        assertArrayEquals(new double[]{NaN, 1.5, 3.166667, 3.055556, 4.351852, 5.450617, 5.150206, 6.383402},
                result, 1e-5);
    }

    @Test
    void calculate_mixedSeries_period3() {
        double[] result = Ema.calculate(new double[]{1, 2, 4, 3, 5, 6, 5, 7}, 3);

        assertArrayEquals(new double[]{NaN, NaN, 2.333333, 2.666667, 3.833333, 4.916667, 4.958333, 5.979167},
                result, 1e-5);
    }

    @Test
    void calculate_leadingNaNs_theSeriesStartsAtTheFirstRealNumber() {
        double[] result = Ema.calculate(new double[]{NaN, NaN, 1, 3, 2, 4}, 2);

        assertArrayEquals(new double[]{NaN, NaN, NaN, 2, 2, 3.333333}, result, 1e-5);
    }

    @Test
    void calculate_period1_returnsTheValuesThemselves() {
        assertArrayEquals(new double[]{5, 6, 7}, Ema.calculate(new double[]{5, 6, 7}, 1), 1e-9);
        assertArrayEquals(new double[]{NaN, 5, 6}, Ema.calculate(new double[]{NaN, 5, 6}, 1), 1e-9);
    }

    @Test
    void calculate_fewerRealNumbersThanThePeriod_isAllNaN() {
        assertArrayEquals(new double[]{NaN, NaN}, Ema.calculate(new double[]{1, 2}, 3), 1e-9);
        // three entries, but only two of them are real numbers
        assertArrayEquals(new double[]{NaN, NaN, NaN}, Ema.calculate(new double[]{NaN, 1, 2}, 3), 1e-9);
    }

    @Test
    void calculate_allNaNInput_isAllNaN() {
        assertArrayEquals(new double[]{NaN, NaN}, Ema.calculate(new double[]{NaN, NaN}, 2), 1e-9);
    }

    @Test
    void calculate_emptyInput_returnsEmptyArray() {
        assertEquals(0, Ema.calculate(new double[]{}, 3).length);
    }

    @Test
    void calculate_followsTheEmaRuleAfterTheSeed() {
        double[] prices = new double[60];
        for (int i = 0; i < prices.length; i++) {
            prices[i] = 100 + Math.sin(i * 0.4) * 8 + i * 0.1;
        }
        int period = 10;
        double k = 2.0 / (period + 1);

        double[] result = Ema.calculate(prices, period);

        for (int i = 0; i < period - 1; i++) {
            assertTrue(Double.isNaN(result[i]));
        }
        double seedAverage = 0;
        for (int i = 0; i < period; i++) {
            seedAverage += prices[i];
        }
        assertEquals(seedAverage / period, result[period - 1], 1e-9);
        for (int i = period; i < prices.length; i++) {
            assertEquals(prices[i] * k + result[i - 1] * (1 - k), result[i], 1e-9);
        }
    }

    @Test
    void calculate_doesNotModifyTheInput() {
        double[] values = {NaN, 3, 1, 2, 5};

        Ema.calculate(values, 2);

        assertArrayEquals(new double[]{NaN, 3, 1, 2, 5}, values, 0.0);
    }

    @Test
    void calculate_valuesDoNotDependOnLaterPrices() {
        double[] prices = {10, 11, 12, 11, 13, 14, 13, 15};

        double[] full = Ema.calculate(prices, 3);
        double[] firstFive = Ema.calculate(Arrays.copyOf(prices, 5), 3);

        assertArrayEquals(Arrays.copyOf(full, 5), firstFive, 1e-9);
    }

    @Test
    void calculate_nanAfterTheSeriesStarted_throws() {
        assertThrows(IllegalArgumentException.class, () -> Ema.calculate(new double[]{NaN, 1, NaN, 2}, 2));
    }

    @Test
    void calculate_infiniteValue_throws() {
        assertThrows(IllegalArgumentException.class, () ->
                Ema.calculate(new double[]{1, Double.POSITIVE_INFINITY, 3}, 2));
        assertThrows(IllegalArgumentException.class, () ->
                Ema.calculate(new double[]{Double.POSITIVE_INFINITY, 1, 2}, 2));
    }

    @Test
    void calculate_nullValues_throws() {
        assertThrows(IllegalArgumentException.class, () -> Ema.calculate(null, 3));
    }

    @Test
    void calculate_periodBelowOne_throws() {
        assertThrows(IllegalArgumentException.class, () -> Ema.calculate(new double[]{1, 2, 3}, 0));
        assertThrows(IllegalArgumentException.class, () -> Ema.calculate(new double[]{1, 2, 3}, -1));
    }
}