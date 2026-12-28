package com.equilytics.smartapi.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "smartapi")
public record SmartApiProperties(
        boolean enabled,
        String apiKey,
        String clientCode,
        String pin,
        String totpSecret,
        String baseUrl,
        String localIp,
        String publicIp,
        String macAddress,
        Duration timeout
) {

    @Override
    public String toString() {
        return "SmartApiProperties[enabled=" + enabled
                + ", credentials=hidden]";
    }
}