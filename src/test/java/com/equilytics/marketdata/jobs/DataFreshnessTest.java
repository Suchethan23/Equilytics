package com.equilytics.marketdata.jobs;

import org.junit.jupiter.api.Test;
import java.time.*;
import static com.equilytics.marketdata.entity.CandleInterval.*;
import static org.junit.jupiter.api.Assertions.*;

class DataFreshnessTest {
    private final ZoneId zone=ZoneId.of("Asia/Kolkata");
    private final LocalDate date=LocalDate.of(2026,12,28);
    private final ExchangeCalendarService.Session session=new ExchangeCalendarService.Session(date,date.atTime(15,30).atZone(zone).toInstant());
    private final Instant latest=date.atStartOfDay(zone).toInstant();
    @Test void noGuessingAndNoInventedIntradayGaps() {
        assertEquals("NO_DATA",DataFreshness.classify(ONE_DAY,null,0,100,session,zone));
        assertEquals("CALENDAR_UNKNOWN",DataFreshness.classify(ONE_DAY,latest,100,100,null,zone));
        assertEquals("INTRADAY_UNVERIFIED",DataFreshness.classify(ONE_MINUTE,latest,100,100,session,zone));
    }
    @Test void comparesTradingDatesNotUtcDates() {
        assertEquals("STALE",DataFreshness.classify(ONE_DAY,latest.minus(Duration.ofDays(4)),100,100,session,zone));
        assertEquals("SESSION_PRESENT",DataFreshness.classify(ONE_DAY,latest,100,100,session,zone));
        assertEquals("LIMITED_HISTORY",DataFreshness.classify(ONE_DAY,latest,99,100,session,zone));
    }
}
