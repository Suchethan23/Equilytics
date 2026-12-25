package com.equilytics.smartapi.historical;

import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.smartapi.auth.SmartApiSessionManager;
import com.equilytics.smartapi.exception.SmartApiException;
import com.equilytics.smartapi.http.SmartApiHttpClient;
import com.equilytics.smartapi.http.SmartApiResponse;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// Calls getCandleData once and turns the reply into SmartApiCandleRow objects.
// It does not split long ranges or retry: that is SmartApiCandleProvider's job.
public class SmartApiHistoricalClient implements CandleRowSource {

    private static final String PATH = "/rest/secure/angelbroking/historical/v1/getCandleData";

    // Angel One wants dates as "2026-12-18 09:15", in Indian time, with no zone marker.
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter REQUEST_DATE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(IST);

    // Candle times come back like "2021-02-08T09:15:00+0530" (offset without a colon).
    private static final DateTimeFormatter OFFSET_WITHOUT_COLON =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssZ");

    private final SmartApiHttpClient http;
    private final SmartApiSessionManager sessions;

    public SmartApiHistoricalClient(SmartApiHttpClient http, SmartApiSessionManager sessions) {
        this.http = http;
        this.sessions = sessions;
    }

    @Override
    public List<SmartApiCandleRow> fetch(String exchange, String symbolToken,
                                         CandleInterval interval, Instant from, Instant to) {
        Map<String, String> body = Map.of(
                "exchange", exchange,
                "symboltoken", symbolToken,
                "interval", apiName(interval),
                "fromdate", formatDate(from),
                "todate", formatDate(to));

        CandleResponse response = sessions.withToken(jwt ->
                http.post(PATH, body, jwt, CandleResponse.class));
        return parseRows(response.data());
    }

    // Written out on purpose: renaming a CandleInterval constant can never silently change what we send.
    static String apiName(CandleInterval interval) {
        return switch (interval) {
            case ONE_MINUTE -> "ONE_MINUTE";
            case THREE_MINUTE -> "THREE_MINUTE";
            case FIVE_MINUTE -> "FIVE_MINUTE";
            case TEN_MINUTE -> "TEN_MINUTE";
            case FIFTEEN_MINUTE -> "FIFTEEN_MINUTE";
            case THIRTY_MINUTE -> "THIRTY_MINUTE";
            case ONE_HOUR -> "ONE_HOUR";
            case ONE_DAY -> "ONE_DAY";
        };
    }

    static String formatDate(Instant instant) {
        return REQUEST_DATE.format(instant);
    }

    // Each row is [timestamp, open, high, low, close, volume].
    static List<SmartApiCandleRow> parseRows(List<List<Object>> data) {
        if (data == null) {
            return List.of();
        }
        List<SmartApiCandleRow> rows = new ArrayList<>(data.size());
        for (List<Object> row : data) {
            try {
                rows.add(new SmartApiCandleRow(
                        parseTimestamp(String.valueOf(row.get(0))),
                        decimal(row.get(1)), decimal(row.get(2)),
                        decimal(row.get(3)), decimal(row.get(4)),
                        ((Number) row.get(5)).longValue()));
            } catch (RuntimeException e) {
                throw new SmartApiException("Could not read candle row " + row + ": " + e.getMessage(), e);
            }
        }
        return rows;
    }

    static Instant parseTimestamp(String text) {
        try {
            return OffsetDateTime.parse(text, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant();
        } catch (DateTimeParseException withColon) {
            return OffsetDateTime.parse(text, OFFSET_WITHOUT_COLON).toInstant();
        }
    }

    private static BigDecimal decimal(Object value) {
        return new BigDecimal(String.valueOf(value));
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CandleResponse(boolean status, String message, String errorcode,
                                 List<List<Object>> data) implements SmartApiResponse {
    }
}