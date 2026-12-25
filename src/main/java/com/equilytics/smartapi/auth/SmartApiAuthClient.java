package com.equilytics.smartapi.auth;

import com.equilytics.smartapi.http.SmartApiHttpClient;
import com.equilytics.smartapi.http.SmartApiResponse;
import com.equilytics.smartapi.exception.SmartApiAuthException;
import com.equilytics.smartapi.exception.SmartApiException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Clock;
import java.util.Map;

// Logs in with client code + PIN + a fresh TOTP and returns the session.
public class SmartApiAuthClient {

    private static final String LOGIN_PATH = "/rest/auth/angelbroking/user/v1/loginByPassword";

    private final SmartApiHttpClient http;
    private final SmartApiCredentials credentials;
    private final TotpGenerator totpGenerator;
    private final Clock clock;

    public SmartApiAuthClient(SmartApiHttpClient http, SmartApiCredentials credentials,
                              TotpGenerator totpGenerator, Clock clock) {
        this.http = http;
        this.credentials = credentials;
        this.totpGenerator = totpGenerator;
        this.clock = clock;
    }

    public SmartApiSession login() {
        Map<String, String> body = Map.of(
                "clientcode", credentials.clientCode(),
                "password", credentials.pin(),
                "totp", totpGenerator.generate(credentials.totpSecret()));

        LoginResponse response;
        try {
            response = http.post(LOGIN_PATH, body, null, LoginResponse.class);
        } catch (SmartApiException e) {
            throw new SmartApiAuthException("Login failed: " + e.getMessage(),
                    e.getHttpStatus(), e.getErrorCode(), e);
        }

        LoginData data = response.data();
        if (data == null || data.jwtToken() == null || data.jwtToken().isBlank()) {
            throw new SmartApiAuthException("Login reply contained no token");
        }
        return new SmartApiSession(data.jwtToken(), data.refreshToken(), data.feedToken(),
                clock.instant());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LoginResponse(boolean status, String message, String errorcode,
                                LoginData data) implements SmartApiResponse {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LoginData(String jwtToken, String refreshToken, String feedToken) {
    }
}