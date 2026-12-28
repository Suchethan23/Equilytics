package com.equilytics.smartapi.quote;

import com.equilytics.smartapi.auth.SmartApiSessionManager;
import com.equilytics.smartapi.exception.SmartApiException;
import com.equilytics.smartapi.http.SmartApiHttpClient;
import com.equilytics.smartapi.http.SmartApiResponse;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.Map;

// Real-time price of one instrument, from Angel One's Market Data (quote) API.
// Live data is only returned while the market is open.
public class SmartApiQuoteClient {

    private static final String PATH = "/rest/secure/angelbroking/market/v1/quote";

    private final SmartApiHttpClient http;
    private final SmartApiSessionManager sessions;

    public SmartApiQuoteClient(SmartApiHttpClient http, SmartApiSessionManager sessions) {
        this.http = http;
        this.sessions = sessions;
    }

    // mode FULL returns everything Angel One has (LTP and OHLC modes return less).
    public SmartApiQuote getQuote(String exchange, String symbolToken) {
        Map<String, Object> body = Map.of(
                "mode", "FULL",
                "exchangeTokens", Map.of(exchange, List.of(symbolToken)));

        QuoteResponse response = sessions.withToken(jwt ->
                http.post(PATH, body, jwt, QuoteResponse.class));

        QuoteData data = response.data();
        if (data == null || data.fetched() == null || data.fetched().isEmpty()) {
            boolean closed = data != null && data.unfetched() != null && data.unfetched().stream()
                    .anyMatch(u -> "Market closed".equals(u.message()));
            throw new SmartApiException(closed ? "No quote returned: Market closed" : "No quote returned");
        }
        return data.fetched().get(0);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record QuoteResponse(boolean status, String message, String errorcode,
                                QuoteData data) implements SmartApiResponse {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record QuoteData(List<SmartApiQuote> fetched, List<Unfetched> unfetched) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Unfetched(String exchange, String symbolToken, String message, String errorCode) {
    }
}