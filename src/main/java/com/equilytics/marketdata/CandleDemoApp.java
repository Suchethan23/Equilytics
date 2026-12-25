package com.equilytics.marketdata;

import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.marketdata.repository.InMemoryCandleRepository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

public class CandleDemoApp {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    public static void main(String[] args) {
        InMemoryCandleRepository repo = new InMemoryCandleRepository();

        // saved out of order on purpose, to show that find() sorts oldest first
        repo.saveAll(List.of(
                candle("2026-12-16T18:30:00Z", "1298.75", "1310.40", "1290.00", "1292.30", 4_875_210),
                candle("2026-12-14T18:30:00Z", "1280.00", "1295.50", "1275.25", "1286.50", 5_400_321),
                candle("2026-12-15T18:30:00Z", "1286.50", "1301.00", "1280.10", "1298.75", 6_120_450)));

        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-31T00:00:00Z");

        System.out.println("Stored: " + repo.count(1L, CandleInterval.ONE_DAY));

        for (Candle c : repo.find(1L, CandleInterval.ONE_DAY, from, to)) {
            System.out.println(c.timestamp().atZone(IST).toLocalDate()
                    + "  O=" + c.open() + "  H=" + c.high()
                    + "  L=" + c.low() + "  C=" + c.close()
                    + "  V=" + c.volume());
        }

        System.out.println("Latest: " + repo.findLatestTimestamp(1L, CandleInterval.ONE_DAY)
                .map(t -> t.atZone(IST).toLocalDate())
                .orElse(null));
    }

    // stock id 1 is just a number here; MarketDataService will check it against StockService later
    private static Candle candle(String utcTimestamp, String open, String high,
                                 String low, String close, long volume) {
        return new Candle(1L, CandleInterval.ONE_DAY, Instant.parse(utcTimestamp),
                new BigDecimal(open), new BigDecimal(high),
                new BigDecimal(low), new BigDecimal(close), volume);
    }
}