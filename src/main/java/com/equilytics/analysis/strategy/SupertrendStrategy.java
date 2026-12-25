package com.equilytics.analysis.strategy;

import com.equilytics.analysis.indicator.Supertrend;
import com.equilytics.analysis.indicator.SupertrendResult;

import java.util.Arrays;

public final class SupertrendStrategy {

    private SupertrendStrategy() {
    }

    // One signal per bar, decided at that bar's close:
    // BUY where the trend turns from down to up, SELL where it turns from up to down.
    public static Signal[] signals(SupertrendResult result) {
        if (result == null) {
            throw new IllegalArgumentException("result must not be null");
        }
        int[] direction = result.direction();

        Signal[] signals = new Signal[direction.length];
        Arrays.fill(signals, Signal.NONE);

        for (int i = 1; i < direction.length; i++) {
            // The very first defined bar has an assumed trend, not a real one, so it never signals.
            boolean previousTrendIsDefined = direction[i - 1] != 0;
            if (previousTrendIsDefined && direction[i] != direction[i - 1]) {
                signals[i] = direction[i] == Supertrend.UP ? Signal.BUY : Signal.SELL;
            }
        }
        return signals;
    }
}