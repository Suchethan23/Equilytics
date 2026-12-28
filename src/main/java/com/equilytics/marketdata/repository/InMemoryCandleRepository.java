package com.equilytics.marketdata.repository;

import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import org.springframework.stereotype.Repository;
import org.springframework.context.annotation.Profile;

@Repository
@Profile("test")
public class InMemoryCandleRepository implements CandleRepository {

    // The identity of a candle. A record gives equals/hashCode over exactly these
    // three fields, which is what Candle's own equals (all fields) does not do.
    private record CandleKey(Long stockId, CandleInterval interval, Instant timestamp) {
    }

    private final Map<CandleKey, Candle> store = new ConcurrentHashMap<>();

    @Override
    public void saveAll(List<Candle> candles) {
        for (Candle candle : candles) {
            store.put(keyOf(candle), candle);   // put overwrites, so a later duplicate wins
        }
    }

    @Override
    public List<Candle> find(Long stockId, CandleInterval interval, Instant from, Instant to) {
        return series(stockId, interval)
                .filter(c -> !c.timestamp().isBefore(from) && !c.timestamp().isAfter(to))
                .sorted(Comparator.comparing(Candle::timestamp))
                .toList();
    }

    @Override
    public Optional<Instant> findLatestTimestamp(Long stockId, CandleInterval interval) {
        return series(stockId, interval)
                .map(Candle::timestamp)
                .max(Comparator.naturalOrder());
    }

    @Override
    public long count(Long stockId, CandleInterval interval) {
        return series(stockId, interval).count();
    }

    @Override
    public List<Candle> findLatest(Long stockId, CandleInterval interval, int count) {
        return series(stockId, interval)
                .sorted(Comparator.comparing(Candle::timestamp).reversed())   // newest first
                .limit(count)
                .sorted(Comparator.comparing(Candle::timestamp))              // back to oldest first
                .toList();
    }

    // every stored candle of one stock and one interval
    private Stream<Candle> series(Long stockId, CandleInterval interval) {
        return store.values().stream()
                .filter(c -> c.stockId().equals(stockId) && c.interval() == interval);
    }

    private CandleKey keyOf(Candle candle) {
        return new CandleKey(candle.stockId(), candle.interval(), candle.timestamp());
    }
}