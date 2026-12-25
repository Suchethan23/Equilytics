package com.equilytics.analysis.indicator;

// The three MACD series. Each has one entry per price, with NaN where it is not defined yet.
// The arrays are handed out as they are, so callers must not modify them.
public record MacdResult(double[] macd, double[] signal, double[] histogram) {
}