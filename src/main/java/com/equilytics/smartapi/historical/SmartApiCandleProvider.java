package com.equilytics.smartapi.historical;

import com.equilytics.common.exception.CandleProviderException;
import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.marketdata.provider.CandleProvider;
import com.equilytics.smartapi.exception.SmartApiException;
import com.equilytics.smartapi.exception.SmartApiRateLimitException;
import com.equilytics.smartapi.http.RequestThrottle;
import com.equilytics.stock.entity.Stock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

// The real CandleProvider: asks Angel One for candles and hides every quirk of doing so.
// It splits long ranges, spaces the calls, retries temporary failures, removes duplicates
// and converts rows into Candle objects. MarketDataSyncService only sees the interface.
public class SmartApiCandleProvider implements CandleProvider {

    private static final Logger log = LoggerFactory.getLogger(SmartApiCandleProvider.class);

    // Requests start one day earlier than asked, because Angel One does not document whether
    // fromdate includes a bar stamped exactly at that moment. Results are cut back to [from, to].
    private static final Duration SAFETY_MARGIN = Duration.ofDays(1);

    private final CandleRowSource source;
    private final RequestThrottle throttle;
    private final List<Duration> retryDelays;   // one entry per retry, e.g. 1s, 2s, 4s

    public SmartApiCandleProvider(CandleRowSource source, RequestThrottle throttle,
                                  List<Duration> retryDelays) {
        this.source = source;
        this.throttle = throttle;
        this.retryDelays = List.copyOf(retryDelays);
    }

    @Override
    public List<Candle> fetchCandles(Stock stock, CandleInterval interval, Instant from, Instant to) {
        String token = stock.getSymbolToken();
        if (token == null || token.isBlank()) {
            throw new CandleProviderException("Stock " + stock.getSymbol()
                    + " has no symbol token. Run the instrument import first.");
        }

        // keyed by time: sorts the result and drops bars that two chunks both returned
        Map<Instant, Candle> byTime = new TreeMap<>();
        try {
            for (DateRangeChunker.Range range
                    : DateRangeChunker.split(from.minus(SAFETY_MARGIN), to, maxSpan(interval))) {
                for (SmartApiCandleRow row : fetchWithRetry(stock, token, interval, range)) {
                    if (row.timestamp().isBefore(from) || row.timestamp().isAfter(to)) {
                        continue;
                    }
                    toCandle(stock, interval, row).ifPresent(c -> byTime.put(c.timestamp(), c));
                }
            }
        } catch (SmartApiException e) {
            // all or nothing: a half-filled history must never be returned
            throw new CandleProviderException("Could not fetch " + interval + " candles for "
                    + stock.getSymbol() + ": " + e.getMessage(), e);
        }
        return new ArrayList<>(byTime.values());
    }

    private List<SmartApiCandleRow> fetchWithRetry(Stock stock, String token,
                                                   CandleInterval interval,
                                                   DateRangeChunker.Range range) {
        int retries = 0;
        while (true) {
            throttle.acquire();
            try {
                return source.fetch(stock.getExchange().name(), token, interval,
                        range.from(), range.to());
            } catch (SmartApiException e) {
                if (!isTemporary(e) || retries >= retryDelays.size()) {
                    throw e;
                }
                pause(retryDelays.get(retries++));
            }
        }
    }

    // Failures worth trying again: no connection, an empty or blocked reply (what a throttled
    // call looks like), a server error, or a message about the access rate.
    // These are guesses from forum reports. Tune them once real errors have been seen.
    // Failures worth trying again: Angel One's rate limit (seen for real as HTTP 403 with a
    // plain-text body), no connection, an empty or blocked reply, or a server error.
    static boolean isTemporary(SmartApiException e) {
        int status = e.getHttpStatus();
        return e instanceof SmartApiRateLimitException
                || status == 0 || status == 403 || status == 429 || status >= 500;
    }

    private static void pause(Duration delay) {
        try {
            Thread.sleep(delay.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SmartApiException("Interrupted while waiting to retry", e);
        }
    }

    // Most days Angel One allows per request, minus a safety margin of one day.
    // ONE_MINUTE is cut further: it is capped at 8000 records, which 30 days can exceed.
    static Duration maxSpan(CandleInterval interval) {
        int days = switch (interval) {
            case ONE_MINUTE -> 20;
            case THREE_MINUTE -> 60;
            case FIVE_MINUTE, TEN_MINUTE -> 100;
            case FIFTEEN_MINUTE, THIRTY_MINUTE -> 200;
            case ONE_HOUR -> 400;
            case ONE_DAY -> 2000;
        };
        return Duration.ofDays(days - 1);
    }

    // One bad bar must not block the whole stock, so it is skipped and logged.
    private Optional<Candle> toCandle(Stock stock, CandleInterval interval, SmartApiCandleRow row) {
        try {
            return Optional.of(new Candle(stock.getId(), interval, row.timestamp(),
                    row.open(), row.high(), row.low(), row.close(), row.volume()));
        } catch (IllegalArgumentException e) {
            log.warn("Skipping invalid candle for {} at {}: {}",
                    stock.getSymbol(), row.timestamp(), e.getMessage());
            return Optional.empty();
        }
    }
}