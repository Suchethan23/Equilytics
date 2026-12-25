package com.equilytics.smartapi.auth;

import java.util.ArrayList;
import java.util.List;

// The secrets needed to log in. They come from environment variables, never from code or Git.
//   ANGEL_API_KEY      the API key of your SmartAPI app
//   ANGEL_CLIENT_CODE  your Angel One client code
//   ANGEL_PIN          your login PIN (Angel One's API calls this field "password")
//   ANGEL_TOTP_SECRET  the text shown under the QR code when you enabled TOTP
public record SmartApiCredentials(String apiKey, String clientCode, String pin, String totpSecret) {

    public SmartApiCredentials {
        requireText(apiKey, "apiKey");
        requireText(clientCode, "clientCode");
        requireText(pin, "pin");
        requireText(totpSecret, "totpSecret");
    }

    public static SmartApiCredentials fromEnvironment() {
        List<String> missing = new ArrayList<>();
        String apiKey = read("ANGEL_API_KEY", missing);
        String clientCode = read("ANGEL_CLIENT_CODE", missing);
        String pin = read("ANGEL_PIN", missing);
        String totpSecret = read("ANGEL_TOTP_SECRET", missing);

        if (!missing.isEmpty()) {
            // names only: a value must never appear in a message
            throw new IllegalStateException("Set these environment variables first: "
                    + String.join(", ", missing));
        }
        return new SmartApiCredentials(apiKey, clientCode, pin, totpSecret);
    }

    // A record's automatic toString would print every field, PIN included.
    @Override
    public String toString() {
        return "SmartApiCredentials[hidden]";
    }

    private static String read(String name, List<String> missing) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            missing.add(name);
            return null;
        }
        return value.trim();
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }
}