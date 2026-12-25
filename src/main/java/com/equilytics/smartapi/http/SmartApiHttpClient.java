package com.equilytics.smartapi.http;

import com.equilytics.smartapi.exception.SmartApiException;
import com.equilytics.smartapi.exception.SmartApiRateLimitException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

// The one place that knows how to talk HTTP to Angel One: headers, JSON in, JSON out, errors.
// Login, historical and quote clients all use it, so none of them repeats this code.
public class SmartApiHttpClient {

    private static final boolean DEBUG = "true".equalsIgnoreCase(System.getenv("ANGEL_DEBUG"));

    private final HttpClient httpClient;
    private final SmartApiConfig config;
    private final String apiKey;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public SmartApiHttpClient(SmartApiConfig config, String apiKey) {
        if (config == null || apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("config and apiKey are required");
        }
        this.config = config;
        this.apiKey = apiKey;
        this.httpClient = HttpClient.newBuilder().connectTimeout(config.timeout()).build();
    }

    // POSTs 'body' as JSON to 'path' and returns the reply parsed into 'responseType'.
    // jwtToken is null for the login call and set for every call after it.
    // Throws SmartApiException if the reply is empty, is not JSON, or has status=false.
    public <T extends SmartApiResponse> T post(String path, Object body, String jwtToken,
                                               Class<T> responseType) {
        String json = objectMapper.writeValueAsString(body);

        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(config.baseUrl() + path))
                .timeout(config.timeout())
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("X-ClientLocalIP" , config.localIp())
                .header("X-ClientPublicIP", config.publicIp())
                .header("X-MACAddress", config.macAddress())
                .header("X-PrivateKey", apiKey)
                .header("X-UserType", "USER")
                .header("X-SourceID", "WEB");
        if (jwtToken != null) {
            builder.header("Authorization", bearer(jwtToken));
        }

        HttpResponse<String> response = send(builder.POST(HttpRequest.BodyPublishers.ofString(json)).build());
        if (DEBUG && !path.startsWith("/rest/auth/")) {
            System.out.println("[angel-debug] " + path + " -> HTTP " + response.statusCode()
                    + ": " + abbreviate(response.body(), 600));
        }
        return parse(response, responseType);
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new SmartApiException("Could not reach Angel One: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();   // keep the "I was interrupted" flag set
            throw new SmartApiException("Interrupted while calling Angel One", e);
        }
    }

    private <T extends SmartApiResponse> T parse(HttpResponse<String> response, Class<T> type) {
        int status = response.statusCode();
        String body = response.body();

        // Angel One can answer a rejected or throttled call with an empty, non-JSON body.
        if (body == null || body.isBlank()) {
            throw new SmartApiException("Empty reply from Angel One (HTTP " + status
                    + "). This often means the request was rejected, for example by a rate limit.",
                    status, null);
        }

        // Too many calls in a short time: Angel One answers HTTP 403 with a plain-text body
        // ("Access denied because of exceeding access rate"), not JSON.
        if (status == 429 || (status >= 400 && isRateLimitMessage(body))) {
            throw new SmartApiRateLimitException("Rate limit hit (HTTP " + status + "): "
                    + abbreviate(body, 200), status, null);
        }

        T parsed;
        try {
            parsed = objectMapper.readValue(body, type);
        } catch (JacksonException e) {
            throw new SmartApiException("Reply from Angel One was not the expected JSON (HTTP "
                    + status + "): " + abbreviate(body, 200), status, null, e);
        }

        if (parsed == null || !parsed.status()) {
            String code = parsed == null ? null : parsed.errorcode();
            String message = parsed == null ? "no message" : parsed.message();
            String suffix = (code == null || code.isBlank()) ? "" : " [" + code + "]";
            if (isRateLimitMessage(message)) {
                throw new SmartApiRateLimitException("Rate limit hit: " + message + suffix, status, code);
            }
            throw new SmartApiException("Angel One rejected the request: " + message + suffix,
                    status, code);
        }
        return parsed;
    }

    private static boolean isRateLimitMessage(String text) {
        return text != null && text.toLowerCase().contains("access rate");
    }
    // the login reply carries the token without the "Bearer " prefix, but accept both
    private static String bearer(String jwtToken) {
        return jwtToken.regionMatches(true, 0, "Bearer ", 0, 7) ? jwtToken : "Bearer " + jwtToken;
    }

    private static String abbreviate(String text, int max) {
        String oneLine = text.replaceAll("\\s+", " ").trim();
        return oneLine.length() <= max ? oneLine : oneLine.substring(0, max) + "...";
    }
}