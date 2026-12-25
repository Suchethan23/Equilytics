package com.equilytics.smartapi.historical;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

// Splits a long date range into pieces that Angel One accepts in one request.
final class DateRangeChunker {

    record Range(Instant from, Instant to) {
    }

    private DateRangeChunker() {
    }

    // Consecutive chunks share their boundary instant, so a bar sitting exactly on a boundary
    // can come back twice. The provider removes such duplicates.
    static List<Range> split(Instant from, Instant to, Duration maxSpan) {
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("from must not be after to");
        }
        if (maxSpan.isZero() || maxSpan.isNegative()) {
            throw new IllegalArgumentException("maxSpan must be positive");
        }
        List<Range> chunks = new ArrayList<>();
        Instant start = from;
        while (true) {
            Instant end = start.plus(maxSpan);
            if (!end.isBefore(to)) {
                chunks.add(new Range(start, to));
                return chunks;
            }
            chunks.add(new Range(start, end));
            start = end;
        }
    }
}