package com.equilytics.marketdata.entity;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static com.equilytics.marketdata.entity.CandleInterval.*;
import static org.junit.jupiter.api.Assertions.*;

class CandleIntervalTest {

    @Test
    void duration_ofEachInterval() {
        assertEquals(Duration.ofMinutes(1), ONE_MINUTE.duration());
        assertEquals(Duration.ofMinutes(3), THREE_MINUTE.duration());
        assertEquals(Duration.ofMinutes(5), FIVE_MINUTE.duration());
        assertEquals(Duration.ofMinutes(10), TEN_MINUTE.duration());
        assertEquals(Duration.ofMinutes(15), FIFTEEN_MINUTE.duration());
        assertEquals(Duration.ofMinutes(30), THIRTY_MINUTE.duration());
        assertEquals(Duration.ofHours(1), ONE_HOUR.duration());
        assertEquals(Duration.ofDays(1), ONE_DAY.duration());
    }

    @Test
    void duration_growsWithEachInterval() {
        CandleInterval[] intervals = CandleInterval.values();
        for (int i = 1; i < intervals.length; i++) {
            assertTrue(intervals[i].duration().compareTo(intervals[i - 1].duration()) > 0);
        }
    }
}