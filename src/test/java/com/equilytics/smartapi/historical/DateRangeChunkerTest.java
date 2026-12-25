package com.equilytics.smartapi.historical;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DateRangeChunkerTest {

    private static final Instant FROM = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void split_rangeShorterThanMaxSpan_isOneChunk() {
        Instant to = FROM.plus(Duration.ofDays(5));

        List<DateRangeChunker.Range> chunks = DateRangeChunker.split(FROM, to, Duration.ofDays(10));

        assertEquals(1, chunks.size());
        assertEquals(FROM, chunks.get(0).from());
        assertEquals(to, chunks.get(0).to());
    }

    @Test
    void split_fromEqualsTo_isOneChunk() {
        List<DateRangeChunker.Range> chunks = DateRangeChunker.split(FROM, FROM, Duration.ofDays(10));

        assertEquals(1, chunks.size());
        assertEquals(FROM, chunks.get(0).from());
        assertEquals(FROM, chunks.get(0).to());
    }

    @Test
    void split_longRange_chunksAreContiguousAndCoverTheWholeRange() {
        Instant to = FROM.plus(Duration.ofDays(95));
        Duration maxSpan = Duration.ofDays(30);

        List<DateRangeChunker.Range> chunks = DateRangeChunker.split(FROM, to, maxSpan);

        assertEquals(4, chunks.size());   // 30 + 30 + 30 + 5 days
        assertEquals(FROM, chunks.get(0).from());
        assertEquals(to, chunks.get(chunks.size() - 1).to());
        for (int i = 0; i < chunks.size(); i++) {
            DateRangeChunker.Range chunk = chunks.get(i);
            assertFalse(Duration.between(chunk.from(), chunk.to()).compareTo(maxSpan) > 0);
            if (i > 0) {
                assertEquals(chunks.get(i - 1).to(), chunk.from());   // no gap between chunks
            }
        }
    }

    @Test
    void split_fromAfterTo_throws() {
        assertThrows(IllegalArgumentException.class, () ->
                DateRangeChunker.split(FROM.plusSeconds(1), FROM, Duration.ofDays(10)));
    }

    @Test
    void split_maxSpanNotPositive_throws() {
        assertThrows(IllegalArgumentException.class, () ->
                DateRangeChunker.split(FROM, FROM.plusSeconds(60), Duration.ZERO));
    }
}