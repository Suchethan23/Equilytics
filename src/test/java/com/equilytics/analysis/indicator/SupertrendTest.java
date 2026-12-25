package com.equilytics.analysis.indicator;

import com.equilytics.testsupport.SupertrendFixtures;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class SupertrendTest {

    private static final double NaN = Double.NaN;

    @Test
    void calculate_fourteenBarExample_lineAndDirection() {
        SupertrendFixtures.Bars bars = SupertrendFixtures.fourteenBars();

        SupertrendResult result = Supertrend.calculate(bars.high(), bars.low(), bars.close(), 3, 1.0);

        assertArrayEquals(new double[]{NaN, NaN, 12, 12, 11.722222, 12.648148, 12.648148, 13.100823,
                11.733882, 10.989255, 10.989255, 10.338109, 11.725406, 12.483604}, result.line(), 1e-5);
        assertArrayEquals(new int[]{0, 0, -1, -1, 1, 1, 1, -1, -1, -1, -1, 1, 1, 1}, result.direction());
    }

    @Test
    void calculate_sixtyBarSeries_withTradingViewDefaults() {
        SupertrendFixtures.Bars bars = SupertrendFixtures.sixtyBars();

        SupertrendResult result = Supertrend.calculate(bars.high(), bars.low(), bars.close(), 10, 3.0);

        int[] indexes = {9, 15, 24, 46, 59};
        double[] expectedLine = {121.9500, 113.4354, 127.6646, 89.9495, 109.5558};
        int[] expectedDirection = {Supertrend.DOWN, Supertrend.UP, Supertrend.DOWN, Supertrend.UP, Supertrend.UP};
        for (int k = 0; k < indexes.length; k++) {
            assertEquals(expectedLine[k], result.line()[indexes[k]], 1e-4);
            assertEquals(expectedDirection[k], result.direction()[indexes[k]]);
        }
    }

    @Test
    void calculate_firstDefinedBar_isDownWithTheBandsAroundTheMidpoint() {
        SupertrendFixtures.Bars bars = SupertrendFixtures.fourteenBars();

        SupertrendResult result = Supertrend.calculate(bars.high(), bars.low(), bars.close(), 3, 1.0);

        // bar 2: midpoint 11, ATR 1.0, factor 1.0 -> the upper band is 12
        assertEquals(Supertrend.DOWN, result.direction()[2]);
        assertEquals(12.0, result.line()[2], 1e-9);
        // nothing is defined before it
        assertTrue(Double.isNaN(result.line()[0]) && Double.isNaN(result.line()[1]));
        assertEquals(0, result.direction()[0]);
        assertEquals(0, result.direction()[1]);
    }

    @Test
    void calculate_fewerBarsThanTheAtrPeriod_nothingIsDefined() {
        SupertrendResult result = Supertrend.calculate(new double[]{10, 11}, new double[]{9, 10},
                new double[]{9.5, 10.5}, 3, 1.0);

        assertArrayEquals(new double[]{NaN, NaN}, result.line(), 1e-9);
        assertArrayEquals(new int[]{0, 0}, result.direction());
    }

    @Test
    void calculate_emptyInput_returnsEmptyArrays() {
        SupertrendResult result = Supertrend.calculate(new double[]{}, new double[]{}, new double[]{}, 10, 3.0);

        assertEquals(0, result.line().length);
        assertEquals(0, result.direction().length);
    }

    @Test
    void calculate_lineIsOnTheTrendsSideOfThePrice() {
        for (long seed = 1; seed <= 20; seed++) {
            SupertrendFixtures.Bars bars = SupertrendFixtures.randomBars(150, seed);
            int atrPeriod = 5;

            SupertrendResult result = Supertrend.calculate(bars.high(), bars.low(), bars.close(), atrPeriod, 2.0);

            // from the second defined bar on: in an uptrend the line is below the close, in a downtrend above it
            for (int i = atrPeriod; i < 150; i++) {
                if (result.direction()[i] == Supertrend.UP) {
                    assertTrue(result.line()[i] <= bars.close()[i]);
                } else {
                    assertTrue(result.line()[i] >= bars.close()[i]);
                }
            }
        }
    }

    @Test
    void calculate_insideATrend_theLineOnlyMovesWithTheTrend() {
        for (long seed = 1; seed <= 20; seed++) {
            SupertrendFixtures.Bars bars = SupertrendFixtures.randomBars(150, seed);
            int atrPeriod = 5;

            SupertrendResult result = Supertrend.calculate(bars.high(), bars.low(), bars.close(), atrPeriod, 2.0);

            // skip the first two defined bars: the first trend is only an assumption
            for (int i = atrPeriod + 1; i < 150; i++) {
                if (result.direction()[i] == result.direction()[i - 1]) {
                    if (result.direction()[i] == Supertrend.UP) {
                        assertTrue(result.line()[i] >= result.line()[i - 1]);   // never falls in an uptrend
                    } else {
                        assertTrue(result.line()[i] <= result.line()[i - 1]);   // never rises in a downtrend
                    }
                }
            }
        }
    }

    @Test
    void calculate_doesNotModifyTheInput() {
        SupertrendFixtures.Bars bars = SupertrendFixtures.fourteenBars();
        double[] high = bars.high().clone();
        double[] low = bars.low().clone();
        double[] close = bars.close().clone();

        Supertrend.calculate(high, low, close, 3, 1.0);

        assertArrayEquals(bars.high(), high, 0.0);
        assertArrayEquals(bars.low(), low, 0.0);
        assertArrayEquals(bars.close(), close, 0.0);
    }

    @Test
    void calculate_valuesDoNotDependOnLaterBars() {
        SupertrendFixtures.Bars bars = SupertrendFixtures.sixtyBars();

        SupertrendResult full = Supertrend.calculate(bars.high(), bars.low(), bars.close(), 10, 3.0);
        SupertrendResult firstForty = Supertrend.calculate(Arrays.copyOf(bars.high(), 40),
                Arrays.copyOf(bars.low(), 40), Arrays.copyOf(bars.close(), 40), 10, 3.0);

        assertArrayEquals(Arrays.copyOf(full.line(), 40), firstForty.line(), 1e-9);
        assertArrayEquals(Arrays.copyOf(full.direction(), 40), firstForty.direction());
    }

    @Test
    void calculate_factorNotPositiveOrNotFinite_throws() {
        SupertrendFixtures.Bars bars = SupertrendFixtures.fourteenBars();

        assertThrows(IllegalArgumentException.class, () ->
                Supertrend.calculate(bars.high(), bars.low(), bars.close(), 3, 0));
        assertThrows(IllegalArgumentException.class, () ->
                Supertrend.calculate(bars.high(), bars.low(), bars.close(), 3, -1.0));
        assertThrows(IllegalArgumentException.class, () ->
                Supertrend.calculate(bars.high(), bars.low(), bars.close(), 3, NaN));
        assertThrows(IllegalArgumentException.class, () ->
                Supertrend.calculate(bars.high(), bars.low(), bars.close(), 3, Double.POSITIVE_INFINITY));
    }

    @Test
    void calculate_invalidArrays_orPeriod_throws() {
        SupertrendFixtures.Bars bars = SupertrendFixtures.fourteenBars();

        assertThrows(IllegalArgumentException.class, () ->
                Supertrend.calculate(null, bars.low(), bars.close(), 3, 1.0));
        assertThrows(IllegalArgumentException.class, () ->
                Supertrend.calculate(bars.high(), bars.low(), new double[]{1, 2}, 3, 1.0));
        assertThrows(IllegalArgumentException.class, () ->
                Supertrend.calculate(bars.high(), bars.low(), bars.close(), 0, 1.0));
    }
}