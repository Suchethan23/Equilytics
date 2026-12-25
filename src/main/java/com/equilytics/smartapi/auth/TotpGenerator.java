package com.equilytics.smartapi.auth;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Instant;

// Produces the 6-digit code your authenticator app shows (TOTP, RFC 6238).
// Angel One asks for a fresh code on every login, and generating it here means no phone is needed.
public class TotpGenerator {

    private static final String BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int STEP_SECONDS = 30;   // a new code every 30 seconds
    private static final int DIGITS = 6;

    private final Clock clock;

    public TotpGenerator(Clock clock) {
        this.clock = clock;
    }

    public String generate(String base32Secret) {
        return generate(base32Secret, clock.instant());
    }

    // The time is a parameter so a test can feed the known values from the RFC.
    public String generate(String base32Secret, Instant at) {
        if (base32Secret == null || base32Secret.isBlank()) {
            throw new IllegalArgumentException("TOTP secret must not be blank");
        }
        byte[] key = decodeBase32(base32Secret);

        // 1. How many 30-second steps have passed since 1 Jan 1970 (UTC)?
        long counter = Math.floorDiv(at.getEpochSecond(), STEP_SECONDS);

        // 2. HMAC-SHA1 of that number, using the secret as the key.
        byte[] message = ByteBuffer.allocate(8).putLong(counter).array();
        byte[] hash = hmacSha1(key, message);

        // 3. "Dynamic truncation": the last nibble picks where to read 4 bytes from the hash.
        int offset = hash[hash.length - 1] & 0x0F;
        int binary = ((hash[offset] & 0x7F) << 24)
                | ((hash[offset + 1] & 0xFF) << 16)
                | ((hash[offset + 2] & 0xFF) << 8)
                | (hash[offset + 3] & 0xFF);

        // 4. Keep the last 6 digits, padding with leading zeros ("005924").
        int code = binary % (int) Math.pow(10, DIGITS);
        return String.format("%0" + DIGITS + "d", code);
    }

    private static byte[] hmacSha1(byte[] key, byte[] message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            return mac.doFinal(message);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA1 is not available", e);
        }
    }

    // Authenticator secrets are written in Base32 (letters A-Z and digits 2-7).
    // Spaces, hyphens, "=" padding and lowercase are tolerated.
    static byte[] decodeBase32(String input) {
        String cleaned = input.replace(" ", "").replace("-", "").replace("=", "").toUpperCase();
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException("TOTP secret must not be blank");
        }
        byte[] out = new byte[cleaned.length() * 5 / 8];
        int buffer = 0;
        int bitsLeft = 0;
        int index = 0;
        for (char c : cleaned.toCharArray()) {
            int value = BASE32_ALPHABET.indexOf(c);
            if (value < 0) {
                throw new IllegalArgumentException("TOTP secret is not valid Base32");
            }
            buffer = (buffer << 5) | value;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                out[index++] = (byte) (buffer >> (bitsLeft - 8));
                bitsLeft -= 8;
            }
        }
        return out;
    }
}