package com.equilytics.account;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/** Local fixed-window limit; bounded by the global accepted-attempt cap. */
final class AttemptBudget {
    private static final long WINDOW=Duration.ofMinutes(5).toNanos();
    private long start=System.nanoTime(); private int total;
    private final Map<String,Integer> counts=new HashMap<>();
    synchronized boolean take(String key,long now) {
        if (now-start>=WINDOW) { start=now; total=0; counts.clear(); }
        if (total>=60 || counts.getOrDefault(key,0)>=10) return false;
        total++; counts.merge(key,1,Integer::sum); return true;
    }
}
