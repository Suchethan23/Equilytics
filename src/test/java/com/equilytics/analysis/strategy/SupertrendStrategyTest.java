package com.equilytics.analysis.strategy;

import com.equilytics.analysis.indicator.Supertrend;
import com.equilytics.analysis.indicator.SupertrendResult;
import com.equilytics.testsupport.SupertrendFixtures;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class SupertrendStrategyTest {

    private static SupertrendResult resultWithDirections(int... directions) {
        return new SupertrendResult(new double[directions.length], directions);
    }

    @Test
    void signals_fourteenBarExample_buySellBuy() {
        SupertrendFixtures.Bars bars = SupertrendFixtures.fourteenBars();
        SupertrendResult result = Supertrend.calculate(bars.high(), bars.low(), bars.close(), 3, 1.0);

        Signal[] signals = SupertrendStrategy.signals(result);

        Signal[] expected = new Signal[14];
        Arrays.fill(expected, Signal.NONE);
        expected[4] = Signal.BUY;
        expected[7] = Signal.SELL;
        expected[11] = Signal.BUY;
        assertArrayEquals(expected, signals);
    }

    @Test
    void signals_sixtyBarSeries_withTradingViewDefaults() {
        SupertrendFixtures.Bars bars = SupertrendFixtures.sixtyBars();
        SupertrendResult result = Supertrend.calculate(bars.high(), bars.low(), bars.close(), 10, 3.0);

        Signal[] signals = SupertrendStrategy.signals(result);

        for (int i = 0; i < signals.length; i++) {
            Signal expected = switch (i) {
                case 15, 46 -> Signal.BUY;
                case 24 -> Signal.SELL;
                default -> Signal.NONE;
            };
            assertEquals(expected, signals[i]);
        }
    }

    @Test
    void signals_firstDefinedBarNeverSignals() {
        // the trend goes from "not defined" (0) to the assumed DOWN: that is not a real flip
        Signal[] signals = SupertrendStrategy.signals(resultWithDirections(0, 0, -1, -1));

        assertArrayEquals(new Signal[]{Signal.NONE, Signal.NONE, Signal.NONE, Signal.NONE}, signals);
    }

    @Test
    void signals_everyFlipIsASignal() {
        Signal[] signals = SupertrendStrategy.signals(resultWithDirections(-1, 1, 1, -1, 1));

        assertArrayEquals(new Signal[]{Signal.NONE, Signal.BUY, Signal.NONE, Signal.SELL, Signal.BUY}, signals);
    }

    @Test
    void signals_noFlip_isAllNone() {
        assertArrayEquals(new Signal[]{Signal.NONE, Signal.NONE, Signal.NONE},
                SupertrendStrategy.signals(resultWithDirections(1, 1, 1)));
    }

    @Test
    void signals_alwaysAlternateBetweenBuyAndSell() {
        for (long seed = 1; seed <= 20; seed++) {
            SupertrendFixtures.Bars bars = SupertrendFixtures.randomBars(200, seed);
            SupertrendResult result = Supertrend.calculate(bars.high(), bars.low(), bars.close(), 5, 1.5);

            Signal previous = Signal.NONE;
            for (Signal signal : SupertrendStrategy.signals(result)) {
                if (signal != Signal.NONE) {
                    assertNotEquals(previous, signal);
                    previous = signal;
                }
            }
        }
    }

    @Test
    void signals_emptyResult_returnsEmptyArray() {
        assertEquals(0, SupertrendStrategy.signals(resultWithDirections()).length);
    }

    @Test
    void signals_nullResult_throws() {
        assertThrows(IllegalArgumentException.class, () -> SupertrendStrategy.signals(null));
    }
}