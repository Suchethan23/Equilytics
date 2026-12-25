package com.equilytics.smartapi.http;

import java.time.Duration;

// Non-secret connection settings. Angel One wants three "client identity" headers on every call.
public record SmartApiConfig(String baseUrl, String localIp, String publicIp,
                             String macAddress, Duration timeout) {

    public static final String DEFAULT_BASE_URL = "https://apiconnect.angelone.in";

    public SmartApiConfig {
        requireText(baseUrl, "baseUrl");
        requireText(localIp, "localIp");
        requireText(publicIp, "publicIp");
        requireText(macAddress, "macAddress");
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("timeout must be positive");
        }
        // so that baseUrl + "/rest/..." never produces a double slash
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
    }

    // Optional overrides: ANGEL_BASE_URL, ANGEL_LOCAL_IP, ANGEL_PUBLIC_IP, ANGEL_MAC_ADDRESS
    public static SmartApiConfig fromEnvironment() {
        return new SmartApiConfig(
                env("ANGEL_BASE_URL", DEFAULT_BASE_URL),
                env("ANGEL_LOCAL_IP", "127.0.0.1"),
                env("ANGEL_PUBLIC_IP", "127.0.0.1"),
                env("ANGEL_MAC_ADDRESS", "00:00:00:00:00:00"),
                Duration.ofSeconds(10));
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }
}