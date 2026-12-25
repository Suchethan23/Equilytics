package com.equilytics.analysis.indicator;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class SmaTest {

    private static final double NaN = Double.NaN;

    @Test
    void calculate_referenceVector_period3() {
        double[] result = Sma.calculate(new double[]{10, 11, 12, 11, 13, 14}, 3);

        assertArrayEquals(new double[]{NaN, NaN, 11, 11.333333, 12, 12.666667}, result, 1e-5);
    }

    @Test
    void calculate_period1_returnsThePricesThemselves() {
        double[] result = Sma.calculate(new double[]{5, 6, 7}, 1);

        assertArrayEquals(new double[]{5, 6, 7}, result, 1e-9);
    }

    @Test
    void calculate_periodEqualToLength_onlyTheLastValueIsDefined() {
        double[] result = Sma.calculate(new double[]{2, 4, 6}, 3);

        assertArrayEquals(new double[]{NaN, NaN, 4}, result, 1e-9);
    }

    @Test
    void calculate_shorterThanPeriod_isAllNaN() {
        double[] result = Sma.calculate(new double[]{1, 2}, 3);

        assertArrayEquals(new double[]{NaN, NaN}, result, 1e-9);
    }

    @Test
    void calculate_emptyInput_returnsEmptyArray() {
        assertEquals(0, Sma.calculate(new double[]{}, 3).length);
    }

    @Test
    void calculate_doesNotModifyTheInput() {
        double[] prices = {3, 1, 2, 5};

        Sma.calculate(prices, 2);

        assertArrayEquals(new double[]{3, 1, 2, 5}, prices, 0.0);
    }

    @Test
    void calculate_valuesDoNotDependOnLaterPrices() {
        double[] prices = {10, 11, 12, 11, 13, 14, 13, 15};

        double[] full = Sma.calculate(prices, 3);
        double[] firstFive = Sma.calculate(Arrays.copyOf(prices, 5), 3);

        assertArrayEquals(Arrays.copyOf(full, 5), firstFive, 1e-9);
    }

    @Test
    void calculate_matchesAStraightforwardAverageOnALongerSeries() {
        double[] prices = new double[200];
        for (int i = 0; i < prices.length; i++) {
            prices[i] = 100 + Math.sin(i * 0.3) * 10 + i * 0.05;
        }

        double[] result = Sma.calculate(prices, 20);

        for (int i = 0; i < prices.length; i++) {
            if (i < 19) {
                assertTrue(Double.isNaN(result[i]));
            } else {
                double total = 0;
                for (int j = i - 19; j <= i; j++) {
                    total += prices[j];
                }
                assertEquals(total / 20, result[i], 1e-9);
            }
        }
    }

    @Test
    void calculate_nullPrices_throws() {
        assertThrows(IllegalArgumentException.class, () -> Sma.calculate(null, 3));
    }

    @Test
    void calculate_periodBelowOne_throws() {
        assertThrows(IllegalArgumentException.class, () -> Sma.calculate(new double[]{1, 2, 3}, 0));
        assertThrows(IllegalArgumentException.class, () -> Sma.calculate(new double[]{1, 2, 3}, -1));
    }

    @Test
    void calculate_nanOrInfinitePrice_throws() {
        assertThrows(IllegalArgumentException.class, () -> Sma.calculate(new double[]{1, NaN, 3}, 2));
        assertThrows(IllegalArgumentException.class, () ->
                Sma.calculate(new double[]{1, Double.POSITIVE_INFINITY, 3}, 2));
    }
}