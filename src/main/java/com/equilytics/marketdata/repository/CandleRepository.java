package com.equilytics.marketdata.repository;

import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CandleRepository {

    // Insert or overwrite by identity (stockId + interval + timestamp).
    // If the same identity appears twice in one batch, the later one wins.
    void saveAll(List<Candle> candles);

    // Candles of one stock and interval with from <= timestamp <= to, oldest first.
    // Returns an empty list, never null.
    List<Candle> find(Long stockId, CandleInterval interval, Instant from, Instant to);

    // Timestamp of the newest stored candle, or empty if nothing is stored.
    Optional<Instant> findLatestTimestamp(Long stockId, CandleInterval interval);

    long count(Long stockId, CandleInterval interval);

    // The newest `count` candles of one stock and interval, oldest first (fewer if fewer exist).
    List<Candle> findLatest(Long stockId, CandleInterval interval, int count);
}