package com.equilytics.analysis.indicator;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class RsiTest {

    private static final double NaN = Double.NaN;

    // A 33-day price series. The expected values below come from independent code, not from Rsi.
    private static final double[] CLOSES = {
            44.34, 44.09, 44.15, 43.61, 44.33, 44.83, 45.10, 45.42, 45.84, 46.08, 45.89, 46.03,
            45.61, 46.28, 46.28, 46.00, 46.03, 46.41, 46.22, 45.64, 46.21, 46.25, 45.71, 46.45,
            45.78, 45.35, 44.03, 44.18, 44.22, 44.57, 43.42, 42.66, 43.13};

    @Test
    void calculate_referenceVector_period3() {
        double[] result = Rsi.calculate(new double[]{10, 11, 10.5, 11.5, 12, 11}, 3);

        assertArrayEquals(new double[]{NaN, NaN, NaN, 80, 84.615385, 50}, result, 1e-5);
    }

    @Test
    void calculate_longerSeries_period14() {
        double[] result = Rsi.calculate(CLOSES, 14);

        for (int i = 0; i < 14; i++) {
            assertTrue(Double.isNaN(result[i]));
        }
        double[] expectedFromIndex14 = {70.464135, 66.249619, 66.480942, 69.346853, 66.294713, 57.915021,
                62.880718, 63.208789, 56.011585, 62.339929, 54.670971, 50.386815, 40.019424, 41.492635,
                41.902430, 45.499497, 37.322778, 33.090483, 37.788772};
        assertArrayEquals(expectedFromIndex14, Arrays.copyOfRange(result, 14, result.length), 1e-5);
    }

    @Test
    void calculate_onlyRisingPrices_is100() {
        assertArrayEquals(new double[]{NaN, NaN, NaN, 100, 100, 100},
                Rsi.calculate(new double[]{1, 2, 3, 4, 5, 6}, 3), 1e-9);
    }

    @Test
    void calculate_onlyFallingPrices_is0() {
        assertArrayEquals(new double[]{NaN, NaN, NaN, 0, 0, 0},
                Rsi.calculate(new double[]{6, 5, 4, 3, 2, 1}, 3), 1e-9);
    }

    @Test
    void calculate_flatPrices_isNeutral50() {
        assertArrayEquals(new double[]{NaN, NaN, NaN, 50, 50, 50},
                Rsi.calculate(new double[]{5, 5, 5, 5, 5, 5}, 3), 1e-9);
    }

    @Test
    void calculate_period1_usesOnlyTheLatestMove() {
        // up, down, unchanged
        assertArrayEquals(new double[]{NaN, 100, 0, 50},
                Rsi.calculate(new double[]{1, 2, 1.5, 1.5}, 1), 1e-9);
    }

    @Test
    void calculate_needsPeriodPlusOnePrices() {
        // 3 prices are only 2 changes, so a period of 3 is not possible yet
        assertArrayEquals(new double[]{NaN, NaN, NaN}, Rsi.calculate(new double[]{1, 2, 3}, 3), 1e-9);
        // 4 prices are 3 changes: exactly one value, at the last index
        assertArrayEquals(new double[]{NaN, NaN, NaN, 100}, Rsi.calculate(new double[]{1, 2, 3, 4}, 3), 1e-9);
    }

    @Test
    void calculate_emptyInput_returnsEmptyArray() {
        assertEquals(0, Rsi.calculate(new double[]{}, 14).length);
    }

    @Test
    void calculate_isUnchangedWhenPricesAreScaledOrShifted() {
        double[] scaled = new double[CLOSES.length];
        double[] shifted = new double[CLOSES.length];
        for (int i = 0; i < CLOSES.length; i++) {
            scaled[i] = CLOSES[i] * 10;
            shifted[i] = CLOSES[i] + 50;
        }

        double[] base = Rsi.calculate(CLOSES, 14);

        assertArrayEquals(base, Rsi.calculate(scaled, 14), 1e-9);
        assertArrayEquals(base, Rsi.calculate(shifted, 14), 1e-9);
    }

    @Test
    void calculate_alwaysStaysBetween0And100() {
        Random random = new Random(42);   // fixed seed: the same data on every run
        double[] prices = new double[300];
        prices[0] = 100;
        for (int i = 1; i < prices.length; i++) {
            prices[i] = Math.max(1, prices[i - 1] + random.nextGaussian() * 2);
        }

        double[] result = Rsi.calculate(prices, 14);

        for (int i = 14; i < result.length; i++) {
            assertTrue(result[i] >= 0 && result[i] <= 100);
        }
    }

    @Test
    void calculate_doesNotModifyTheInput() {
        double[] prices = {3, 1, 2, 5, 4};

        Rsi.calculate(prices, 2);

        assertArrayEquals(new double[]{3, 1, 2, 5, 4}, prices, 0.0);
    }

    @Test
    void calculate_valuesDoNotDependOnLaterPrices() {
        double[] full = Rsi.calculate(CLOSES, 14);
        double[] firstTwenty = Rsi.calculate(Arrays.copyOf(CLOSES, 20), 14);

        assertArrayEquals(Arrays.copyOf(full, 20), firstTwenty, 1e-9);
    }

    @Test
    void calculate_nullPrices_throws() {
        assertThrows(IllegalArgumentException.class, () -> Rsi.calculate(null, 14));
    }

    @Test
    void calculate_periodBelowOne_throws() {
        assertThrows(IllegalArgumentException.class, () -> Rsi.calculate(new double[]{1, 2, 3}, 0));
        assertThrows(IllegalArgumentException.class, () -> Rsi.calculate(new double[]{1, 2, 3}, -1));
    }

    @Test
    void calculate_nanOrInfinitePrice_throws() {
        assertThrows(IllegalArgumentException.class, () -> Rsi.calculate(new double[]{1, NaN, 3}, 2));
        assertThrows(IllegalArgumentException.class, () ->
                Rsi.calculate(new double[]{1, Double.POSITIVE_INFINITY, 3}, 2));
    }
}