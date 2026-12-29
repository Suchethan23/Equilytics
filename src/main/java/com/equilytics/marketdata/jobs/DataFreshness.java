package com.equilytics.marketdata.jobs;

import com.equilytics.marketdata.entity.CandleInterval;
import java.time.*;

/** Coverage is an observation, not a guarantee of complete or final provider data. */
public record DataFreshness(long stockId, CandleInterval interval, String state, Instant latestStored,
                            LocalDate targetSession, Instant targetClose, int observedBars,
                            int minimumBars, boolean eligible, boolean needsJob) {
    static String classify(CandleInterval interval, Instant latest, int bars, int minimum,
                           ExchangeCalendarService.Session target, ZoneId zone) {
        if (latest == null) return "NO_DATA";
        if (interval != CandleInterval.ONE_DAY) return "INTRADAY_UNVERIFIED";
        if (target == null) return "CALENDAR_UNKNOWN";
        if (latest.atZone(zone).toLocalDate().isBefore(target.date())) return "STALE";
        return bars < minimum ? "LIMITED_HISTORY" : "SESSION_PRESENT";
    }
}
