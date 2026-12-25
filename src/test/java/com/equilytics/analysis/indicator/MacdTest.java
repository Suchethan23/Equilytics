package com.equilytics.analysis.indicator;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class MacdTest {

    private static final double NaN = Double.NaN;

    private static int firstDefined(double[] values) {
        for (int i = 0; i < values.length; i++) {
            if (!Double.isNaN(values[i])) {
                return i;
            }
        }
        return -1;
    }

    private static double[] pricesOfLength(int length) {
        double[] prices = new double[length];
        for (int i = 0; i < length; i++) {
            prices[i] = 100 + i * 0.5 + (i % 3);
        }
        return prices;
    }

    @Test
    void calculate_referenceVector_smallPeriods() {
        MacdResult result = Macd.calculate(new double[]{1, 2, 4, 3, 5, 6, 5, 7}, 2, 3, 2);

        assertArrayEquals(new double[]{NaN, NaN, 0.833333, 0.388889, 0.518519, 0.533951, 0.191872, 0.404235},
                result.macd(), 1e-5);
        assertArrayEquals(new double[]{NaN, NaN, NaN, 0.611111, 0.549383, 0.539095, 0.307613, 0.372028},
                result.signal(), 1e-5);
        assertArrayEquals(new double[]{NaN, NaN, NaN, -0.222222, -0.030864, -0.005144, -0.115741, 0.032207},
                result.histogram(), 1e-5);
    }

    @Test
    void calculate_standardPeriods_warmUpEndsAtTheRightIndexes() {
        MacdResult result = Macd.calculate(pricesOfLength(40), 12, 26, 9);

        assertEquals(25, firstDefined(result.macd()));        // slow period - 1
        assertEquals(33, firstDefined(result.signal()));      // 25 + signal period - 1
        assertEquals(33, firstDefined(result.histogram()));
    }

    @Test
    void calculate_isBuiltFromTheEmaOfThePrices() {
        double[] prices = pricesOfLength(60);

        MacdResult result = Macd.calculate(prices, 5, 12, 4);

        double[] fast = Ema.calculate(prices, 5);
        double[] slow = Ema.calculate(prices, 12);
        for (int i = 11; i < prices.length; i++) {
            assertEquals(fast[i] - slow[i], result.macd()[i], 1e-9);
        }
        assertArrayEquals(Ema.calculate(result.macd(), 4), result.signal(), 1e-9);
        for (int i = 0; i < prices.length; i++) {
            if (!Double.isNaN(result.signal()[i])) {
                assertEquals(result.macd()[i] - result.signal()[i], result.histogram()[i], 1e-9);
            }
        }
    }

    @Test
    void calculate_constantPrices_giveZeroEverywhereItIsDefined() {
        double[] prices = new double[40];
        Arrays.fill(prices, 50);

        MacdResult result = Macd.calculate(prices, 12, 26, 9);

        for (int i = 33; i < prices.length; i++) {
            assertEquals(0.0, result.macd()[i], 1e-9);
            assertEquals(0.0, result.signal()[i], 1e-9);
            assertEquals(0.0, result.histogram()[i], 1e-9);
        }
    }

    @Test
    void calculate_enoughForMacdButNotForSignal_signalAndHistogramAreNaN() {
        // 3 prices: the slow EMA (period 3) exists at index 2, but the signal (period 2) needs one more value
        MacdResult result = Macd.calculate(new double[]{1, 2, 4}, 2, 3, 2);

        assertArrayEquals(new double[]{NaN, NaN, 0.833333}, result.macd(), 1e-5);
        assertArrayEquals(new double[]{NaN, NaN, NaN}, result.signal(), 1e-9);
        assertArrayEquals(new double[]{NaN, NaN, NaN}, result.histogram(), 1e-9);
    }

    @Test
    void calculate_fewerPricesThanTheSlowPeriod_isAllNaN() {
        MacdResult result = Macd.calculate(new double[]{1, 2}, 2, 3, 2);

        assertArrayEquals(new double[]{NaN, NaN}, result.macd(), 1e-9);
        assertArrayEquals(new double[]{NaN, NaN}, result.signal(), 1e-9);
        assertArrayEquals(new double[]{NaN, NaN}, result.histogram(), 1e-9);
    }

    @Test
    void calculate_emptyInput_returnsEmptyArrays() {
        MacdResult result = Macd.calculate(new double[]{}, 12, 26, 9);

        assertEquals(0, result.macd().length);
        assertEquals(0, result.signal().length);
        assertEquals(0, result.histogram().length);
    }

    @Test
    void calculate_doesNotModifyTheInput() {
        double[] prices = {3, 1, 2, 5, 4, 6};

        Macd.calculate(prices, 2, 3, 2);

        assertArrayEquals(new double[]{3, 1, 2, 5, 4, 6}, prices, 0.0);
    }

    @Test
    void calculate_valuesDoNotDependOnLaterPrices() {
        double[] prices = pricesOfLength(50);

        MacdResult full = Macd.calculate(prices, 12, 26, 9);
        MacdResult firstForty = Macd.calculate(Arrays.copyOf(prices, 40), 12, 26, 9);

        assertArrayEquals(Arrays.copyOf(full.macd(), 40), firstForty.macd(), 1e-9);
        assertArrayEquals(Arrays.copyOf(full.signal(), 40), firstForty.signal(), 1e-9);
        assertArrayEquals(Arrays.copyOf(full.histogram(), 40), firstForty.histogram(), 1e-9);
    }

    @Test
    void calculate_nullPrices_throws() {
        assertThrows(IllegalArgumentException.class, () -> Macd.calculate(null, 12, 26, 9));
    }

    @Test
    void calculate_anyPeriodBelowOne_throws() {
        double[] prices = pricesOfLength(40);

        assertThrows(IllegalArgumentException.class, () -> Macd.calculate(prices, 0, 26, 9));
        assertThrows(IllegalArgumentException.class, () -> Macd.calculate(prices, 12, 0, 9));
        assertThrows(IllegalArgumentException.class, () -> Macd.calculate(prices, 12, 26, 0));
    }

    @Test
    void calculate_fastPeriodNotSmallerThanSlow_throws() {
        double[] prices = pricesOfLength(40);

        assertThrows(IllegalArgumentException.class, () -> Macd.calculate(prices, 26, 26, 9));
        assertThrows(IllegalArgumentException.class, () -> Macd.calculate(prices, 30, 26, 9));
    }

    @Test
    void calculate_nanOrInfinitePrice_throws() {
        assertThrows(IllegalArgumentException.class, () -> Macd.calculate(new double[]{NaN, 1, 2, 3}, 2, 3, 2));
        assertThrows(IllegalArgumentException.class, () ->
                Macd.calculate(new double[]{1, Double.POSITIVE_INFINITY, 3, 4}, 2, 3, 2));
    }
}