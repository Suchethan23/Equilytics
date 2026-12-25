package com.equilytics.analysis.indicator;

// The Supertrend line and the trend it is in, one entry per bar.
// line: NaN until the first ATR exists.
// direction: Supertrend.UP, Supertrend.DOWN, or 0 while it is not defined yet.
// The arrays are handed out as they are, so callers must not modify them.
public record SupertrendResult(double[] line, int[] direction) {
}