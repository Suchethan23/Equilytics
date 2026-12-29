package com.equilytics.smartapi;

import java.util.*;

/** Shared validation of provider NSE EQ identities, not security identity verification. */
public final class ScripIdentityValidator {
    private ScripIdentityValidator() {}
    public static void validate(List<ScripEntry> entries) {
        if (entries == null) throw new IllegalArgumentException("Missing instrument entries");
        Set<String> names = new HashSet<>(), tokens = new HashSet<>();
        for (ScripEntry e : entries) {
            if (e == null || !"NSE".equals(e.exchSeg()) || (e.instrumenttype() != null && !e.instrumenttype().isEmpty())
                    || e.name() == null || !e.name().matches("[A-Z0-9&._-]{1,50}")
                    || e.token() == null || !e.token().matches("[0-9]{1,50}")
                    || !Objects.equals(e.symbol(), e.name() + "-EQ") || !names.add(e.name()) || !tokens.add(e.token()))
                throw new IllegalArgumentException("Invalid or duplicate equity identity");
        }
    }
}
