package com.equilytics.smartapi.historical;

import com.equilytics.common.exception.CandleProviderException;
import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.smartapi.exception.SmartApiException;
import com.equilytics.smartapi.exception.SmartApiRateLimitException;
import com.equilytics.smartapi.http.RequestThrottle;
import com.equilytics.stock.entity.Stock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static com.equilytics.marketdata.entity.CandleInterval.ONE_DAY;
import static org.junit.jupiter.api.Assertions.*;

class SmartApiCandleProviderTest {

    private static final Instant D1 = Instant.parse("2026-12-14T18:30:00Z");   // midnight IST, 15 Dec
    private static final Instant D2 = Instant.parse("2026-12-15T18:30:00Z");
    private static final Instant D3 = Instant.parse("2026-12-16T18:30:00Z");
    private static final Instant D4 = Instant.parse("2026-12-17T18:30:00Z");

    // A hand-made source: returns 'rows' on every call (like an API that ignores the range),
    // records each call, and can be told to fail its first calls.
    private static class FakeSource implements CandleRowSource {
        List<SmartApiCandleRow> rows = List.of();
        final List<SmartApiException> failures = new ArrayList<>();   // thrown one per call, in order
        final List<Instant[]> calls = new ArrayList<>();

        @Override
        public List<SmartApiCandleRow> fetch(String exchange, String symbolToken,
                                             CandleInterval interval, Instant from, Instant to) {
            calls.add(new Instant[]{from, to});
            if (!failures.isEmpty()) {
                throw failures.remove(0);
            }
            return rows;
        }
    }

    private FakeSource source;
    private SmartApiCandleProvider provider;
    private Stock stock;

    @BeforeEach
    void setUp() {
        source = new FakeSource();
        provider = new SmartApiCandleProvider(source, new RequestThrottle(Duration.ZERO),
                List.of(Duration.ZERO, Duration.ZERO));
        stock = new Stock("RELIANCE", "Reliance", Stock.Exchange.NSE, null, null);
        stock.setId(7L);
        stock.setSymbolToken("2885");
    }

    private static SmartApiCandleRow row(Instant ts, String price) {
        BigDecimal p = new BigDecimal(price);
        return new SmartApiCandleRow(ts, p, p, p, p, 1000);
    }

    private static List<Instant> times(List<Candle> candles) {
        return candles.stream().map(Candle::timestamp).toList();
    }

    @Test
    void fetchCandles_convertsRowsToCandles_oldestFirst() {
        source.rows = List.of(row(D3, "103"), row(D1, "101"), row(D2, "102"));

        List<Candle> result = provider.fetchCandles(stock, ONE_DAY, D1, D4);

        assertEquals(List.of(D1, D2, D3), times(result));
        assertEquals(stock.getId(), result.get(0).stockId());
        assertEquals(ONE_DAY, result.get(0).interval());
    }

    @Test
    void fetchCandles_dropsRowsOutsideTheRequestedRange() {
        source.rows = List.of(row(D1, "101"), row(D2, "102"), row(D3, "103"), row(D4, "104"));

        List<Candle> result = provider.fetchCandles(stock, ONE_DAY, D2, D3);

        assertEquals(List.of(D2, D3), times(result));
    }

    @Test
    void fetchCandles_asksOneDayEarlierThanRequested() {
        provider.fetchCandles(stock, ONE_DAY, D2, D4);

        assertEquals(D2.minus(Duration.ofDays(1)), source.calls.get(0)[0]);
        assertEquals(D4, source.calls.get(0)[1]);
    }

    @Test
    void fetchCandles_longRange_isSplitIntoChunksWithinTheApiLimit() {
        Instant to = Instant.parse("2026-12-18T10:00:00Z");
        Instant from = to.minus(Duration.ofDays(5000));

        provider.fetchCandles(stock, ONE_DAY, from, to);

        assertEquals(3, source.calls.size());   // 5001 days at up to 1999 days each
        for (Instant[] call : source.calls) {
            assertTrue(Duration.between(call[0], call[1]).toDays() <= 1999);
        }
        assertEquals(from.minus(Duration.ofDays(1)), source.calls.get(0)[0]);
        assertEquals(to, source.calls.get(2)[1]);
    }

    @Test
    void fetchCandles_barReturnedByTwoChunks_isKeptOnce() {
        Instant to = Instant.parse("2026-12-18T10:00:00Z");
        source.rows = List.of(row(to.minus(Duration.ofDays(2)), "100"));   // every chunk returns it

        List<Candle> result = provider.fetchCandles(stock, ONE_DAY, to.minus(Duration.ofDays(5000)), to);

        assertEquals(1, result.size());
        assertTrue(source.calls.size() > 1);
    }

    @Test
    void fetchCandles_invalidRow_isSkippedAndTheRestIsKept() {
        BigDecimal ten = new BigDecimal("10");
        BigDecimal five = new BigDecimal("5");
        SmartApiCandleRow highBelowLow = new SmartApiCandleRow(D2, ten, five, ten, ten, 1000);
        source.rows = List.of(row(D1, "101"), highBelowLow, row(D3, "103"));

        List<Candle> result = provider.fetchCandles(stock, ONE_DAY, D1, D4);

        assertEquals(List.of(D1, D3), times(result));
    }

    @Test
    void fetchCandles_stockWithoutToken_throwsAndDoesNotCallTheSource() {
        stock.setSymbolToken(null);

        assertThrows(CandleProviderException.class, () ->
                provider.fetchCandles(stock, ONE_DAY, D1, D4));
        assertEquals(0, source.calls.size());
    }

    @Test
    void fetchCandles_temporaryFailure_isRetried() {
        source.failures.add(new SmartApiException("Empty reply", 403, null));
        source.failures.add(new SmartApiException("Empty reply", 403, null));
        source.rows = List.of(row(D1, "101"));

        List<Candle> result = provider.fetchCandles(stock, ONE_DAY, D1, D4);

        assertEquals(1, result.size());
        assertEquals(3, source.calls.size());   // two failures, then success
    }

    @Test
    void fetchCandles_failureAfterAllRetries_throwsCandleProviderException() {
        for (int i = 0; i < 5; i++) {
            source.failures.add(new SmartApiException("Empty reply", 403, null));
        }

        CandleProviderException e = assertThrows(CandleProviderException.class, () ->
                provider.fetchCandles(stock, ONE_DAY, D1, D4));

        assertEquals(3, source.calls.size());   // the first try plus two retries
        assertTrue(e.getCause() instanceof SmartApiException);
    }

    @Test
    void fetchCandles_rejectedRequest_isNotRetried() {
        source.failures.add(new SmartApiException("Angel One rejected the request", 200, "AB1004"));

        assertThrows(CandleProviderException.class, () ->
                provider.fetchCandles(stock, ONE_DAY, D1, D4));

        assertEquals(1, source.calls.size());
    }

    @Test
    void fetchCandles_rateLimitHit_isRetried() {
        source.failures.add(new SmartApiRateLimitException("Rate limit hit", 403, null));
        source.rows = List.of(row(D1, "101"));

        List<Candle> result = provider.fetchCandles(stock, ONE_DAY, D1, D4);

        assertEquals(1, result.size());
        assertEquals(2, source.calls.size());   // one throttled call, then success
    }
}