package com.equilytics.analysis.service;

import com.equilytics.marketdata.entity.CandleInterval;

import java.util.List;

// points: oldest first.
// unfinishedBarExcluded: true if the newest candle was still forming and was left out.
public record AnalysisResult(Long stockId, CandleInterval interval, AnalysisSettings settings,
                             boolean unfinishedBarExcluded, List<AnalysisPoint> points) {
}