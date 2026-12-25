package com.equilytics.smartapi.auth;

import java.time.Instant;

// What a successful login gives us. The jwtToken goes on every later call.
public record SmartApiSession(String jwtToken, String refreshToken, String feedToken,
                              Instant loggedInAt) {

    // never print the tokens
    @Override
    public String toString() {
        return "SmartApiSession[loggedInAt=" + loggedInAt + ", tokens hidden]";
    }
}