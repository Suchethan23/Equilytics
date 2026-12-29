package com.equilytics.account;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

final class AccountRules {
    private AccountRules() {}
    static String email(String raw) {
        if (raw == null) throw new IllegalArgumentException("Valid email required");
        String value = raw.strip().toLowerCase(Locale.ROOT);
        if (value.length() > 254 || !value.matches("[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-z0-9-]+(?:\\.[a-z0-9-]+)+"))
            throw new IllegalArgumentException("Valid email required");
        return value;
    }
    static String label(String raw) {
        if (raw == null || raw.isBlank() || raw.strip().length() > 80 || raw.codePoints().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Name must contain 1 to 80 characters without control characters");
        return raw.strip();
    }
    static boolean loginPasswordAllowed(String password) {
        return password != null && !password.isEmpty() && password.length() <= 72 && password.getBytes(StandardCharsets.UTF_8).length <= 72 && password.indexOf('\0') < 0;
    }
    static void password(String password) {
        if (!loginPasswordAllowed(password) || password.codePointCount(0, password.length()) < 12)
            throw new IllegalArgumentException("Password must contain at least 12 characters and at most 72 UTF-8 bytes");
    }
}
