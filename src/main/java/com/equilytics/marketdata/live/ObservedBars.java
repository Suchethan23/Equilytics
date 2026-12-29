package com.equilytics.marketdata.live;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/** Bounded, in-memory sampled price bars. Never canonical candles or trading signals. */
public final class ObservedBars {
    public record Bar(Instant timestamp, BigDecimal open, BigDecimal high, BigDecimal low, BigDecimal close) {}
    private final List<Bar> bars=new ArrayList<>();
    private Instant last;
    private long sequence=-1;
    public synchronized boolean accept(Instant timestamp,long seq,BigDecimal price) {
        if(timestamp==null || price==null || price.signum()<=0 || seq<0 || (last!=null && (timestamp.isBefore(last)||seq<=sequence))) return false;
        Instant minute=timestamp.truncatedTo(ChronoUnit.MINUTES);
        if(bars.isEmpty() || !bars.getLast().timestamp().equals(minute)) {
            bars.add(new Bar(minute,price,price,price,price));
            if(bars.size()>390)bars.removeFirst();
        } else {
            var b=bars.getLast();bars.set(bars.size()-1,new Bar(minute,b.open(),b.high().max(price),b.low().min(price),price));
        }
        last=timestamp;sequence=seq;return true;
    }
    public synchronized List<Bar> snapshot(){return List.copyOf(bars);}
    public synchronized Instant last(){return last;}
}
