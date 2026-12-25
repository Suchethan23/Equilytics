package com.equilytics.analysis.indicator;

import com.equilytics.testsupport.SupertrendFixtures;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class AtrTest {

    private static final double NaN = Double.NaN;

    // the hand-checkable vector from the spec
    private static final double[] HIGH = {10, 11, 12, 11.5, 13, 12.5};
    private static final double[] LOW = {9, 9.5, 10.5, 10, 11, 11};
    private static final double[] CLOSE = {9.5, 10.5, 11, 10.5, 12.5, 11.5};

    @Test
    void calculate_referenceVector_period3() {
        double[] result = Atr.calculate(HIGH, LOW, CLOSE, 3);

        assertArrayEquals(new double[]{NaN, NaN, 1.333333, 1.388889, 1.759259, 1.672840}, result, 1e-5);
    }

    @Test
    void calculate_period1_isTheTrueRangeItself() {
        // bar 0 is high - low; bar 4 is 2.5 because the high is 2.5 above the previous close
        double[] result = Atr.calculate(HIGH, LOW, CLOSE, 1);

        assertArrayEquals(new double[]{1, 1.5, 1.5, 1.5, 2.5, 1.5}, result, 1e-9);
    }

    @Test
    void calculate_periodEqualToLength_onlyTheLastValueIsDefined() {
        double[] result = Atr.calculate(HIGH, LOW, CLOSE, 6);

        assertArrayEquals(new double[]{NaN, NaN, NaN, NaN, NaN, 9.5 / 6}, result, 1e-9);
    }

    @Test
    void calculate_fewerBarsThanThePeriod_isAllNaN() {
        double[] result = Atr.calculate(new double[]{10, 11}, new double[]{9, 10}, new double[]{9.5, 10.5}, 3);

        assertArrayEquals(new double[]{NaN, NaN}, result, 1e-9);
    }

    @Test
    void calculate_emptyInput_returnsEmptyArray() {
        assertEquals(0, Atr.calculate(new double[]{}, new double[]{}, new double[]{}, 14).length);
    }

    @Test
    void calculate_sameRangeEveryBar_givesThatRange() {
        double[] high = new double[10];
        double[] low = new double[10];
        double[] close = new double[10];
        Arrays.fill(high, 12);
        Arrays.fill(low, 10);
        Arrays.fill(close, 11);

        double[] result = Atr.calculate(high, low, close, 3);

        for (int i = 2; i < result.length; i++) {
            assertEquals(2.0, result[i], 1e-9);
        }
    }

    @Test
    void calculate_isNeverNegative() {
        SupertrendFixtures.Bars bars = SupertrendFixtures.randomBars(200, 7);

        double[] result = Atr.calculate(bars.high(), bars.low(), bars.close(), 14);

        for (int i = 13; i < result.length; i++) {
            assertTrue(result[i] > 0);
        }
    }

    @Test
    void calculate_doesNotModifyTheInput() {
        double[] high = HIGH.clone();
        double[] low = LOW.clone();
        double[] close = CLOSE.clone();

        Atr.calculate(high, low, close, 3);

        assertArrayEquals(HIGH, high, 0.0);
        assertArrayEquals(LOW, low, 0.0);
        assertArrayEquals(CLOSE, close, 0.0);
    }

    @Test
    void calculate_valuesDoNotDependOnLaterBars() {
        SupertrendFixtures.Bars bars = SupertrendFixtures.sixtyBars();

        double[] full = Atr.calculate(bars.high(), bars.low(), bars.close(), 10);
        double[] firstForty = Atr.calculate(Arrays.copyOf(bars.high(), 40), Arrays.copyOf(bars.low(), 40),
                Arrays.copyOf(bars.close(), 40), 10);

        assertArrayEquals(Arrays.copyOf(full, 40), firstForty, 1e-9);
    }

    @Test
    void calculate_nullArray_throws() {
        assertThrows(IllegalArgumentException.class, () -> Atr.calculate(null, LOW, CLOSE, 3));
        assertThrows(IllegalArgumentException.class, () -> Atr.calculate(HIGH, null, CLOSE, 3));
        assertThrows(IllegalArgumentException.class, () -> Atr.calculate(HIGH, LOW, null, 3));
    }

    @Test
    void calculate_arraysOfDifferentLength_throws() {
        assertThrows(IllegalArgumentException.class, () ->
                Atr.calculate(HIGH, LOW, new double[]{9.5, 10.5}, 3));
    }

    @Test
    void calculate_periodBelowOne_throws() {
        assertThrows(IllegalArgumentException.class, () -> Atr.calculate(HIGH, LOW, CLOSE, 0));
        assertThrows(IllegalArgumentException.class, () -> Atr.calculate(HIGH, LOW, CLOSE, -1));
    }

    @Test
    void calculate_nanOrInfinitePrice_throws() {
        assertThrows(IllegalArgumentException.class, () ->
                Atr.calculate(new double[]{10, NaN}, new double[]{9, 9}, new double[]{9.5, 9.5}, 1));
        assertThrows(IllegalArgumentException.class, () ->
                Atr.calculate(new double[]{10, 11}, new double[]{9, 9}, new double[]{9.5, Double.POSITIVE_INFINITY}, 1));
    }

    @Test
    void calculate_highBelowLow_throws() {
        // for example high and low passed in the wrong order
        assertThrows(IllegalArgumentException.class, () -> Atr.calculate(LOW, HIGH, CLOSE, 3));
    }
}