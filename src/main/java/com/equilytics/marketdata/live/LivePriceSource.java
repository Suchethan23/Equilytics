package com.equilytics.marketdata.live;

import java.time.Instant;
import java.util.List;

/** Provider-independent read-only observed-price contract; not a CandleProvider. */
public interface LivePriceSource {
    record Snapshot(String state, Instant lastTick, List<ObservedBars.Bar> bars) {
        public Snapshot { bars=List.copyOf(bars); }
    }
    Snapshot snapshot(long stockId);
}
