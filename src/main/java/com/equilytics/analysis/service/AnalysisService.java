package com.equilytics.analysis.service;

import com.equilytics.analysis.indicator.Ema;
import com.equilytics.analysis.indicator.Macd;
import com.equilytics.analysis.indicator.MacdResult;
import com.equilytics.analysis.indicator.Rsi;
import com.equilytics.analysis.indicator.Sma;
import com.equilytics.analysis.indicator.Supertrend;
import com.equilytics.analysis.indicator.SupertrendResult;
import com.equilytics.analysis.strategy.Signal;
import com.equilytics.analysis.strategy.SupertrendStrategy;
import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.marketdata.service.MarketDataService;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;


@Service
public class AnalysisService {

    static final int MAX_LIMIT = 5000;
    static final int WARM_UP_FACTOR = 10;   // extra history = 10 x the longest indicator period

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final LocalTime SESSION_CLOSE = LocalTime.of(15, 30);

    private final MarketDataService marketDataService;
    private final Clock clock;

    public AnalysisService(MarketDataService marketDataService, Clock clock) {
        this.marketDataService = marketDataService;
        this.clock = clock;
    }

    // The newest `limit` candles of a stock, each with its indicator values.
    public AnalysisResult analyze(Long stockId, CandleInterval interval, int limit, AnalysisSettings settings) {
        if (stockId == null || interval == null || settings == null) {
            throw new IllegalArgumentException("stockId, interval and settings must not be null");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("limit must be between 1 and " + MAX_LIMIT);
        }

        // limit candles to show + warm-up history so the indicators have settled + 1 in case the newest is dropped
        int warmUp = WARM_UP_FACTOR * settings.longestPeriod();
        List<Candle> candles = new ArrayList<>(   // a copy: the repository's list cannot be changed
                marketDataService.getLatestCandles(stockId, interval, limit + warmUp + 1));

        // A candle that is still forming keeps changing, so it must not feed indicators or signals.
        boolean unfinishedBarExcluded = false;
        if (!candles.isEmpty() && !isComplete(candles.get(candles.size() - 1), clock.instant())) {
            candles.remove(candles.size() - 1);
            unfinishedBarExcluded = true;
        }
        if (candles.isEmpty()) {
            return new AnalysisResult(stockId, interval, settings, unfinishedBarExcluded, List.of());
        }

        int bars = candles.size();
        double[] high = new double[bars];
        double[] low = new double[bars];
        double[] close = new double[bars];
        for (int i = 0; i < bars; i++) {
            high[i] = candles.get(i).high().doubleValue();
            low[i] = candles.get(i).low().doubleValue();
            close[i] = candles.get(i).close().doubleValue();
        }

        // The indicators run over everything that was loaded, warm-up included.
        double[] sma = Sma.calculate(close, settings.smaPeriod());
        double[] ema = Ema.calculate(close, settings.emaPeriod());
        double[] rsi = Rsi.calculate(close, settings.rsiPeriod());
        MacdResult macd = Macd.calculate(close, settings.macdFast(), settings.macdSlow(), settings.macdSignal());
        SupertrendResult supertrend = Supertrend.calculate(high, low, close,
                settings.supertrendAtrPeriod(), settings.supertrendFactor());
        Signal[] signals = SupertrendStrategy.signals(supertrend);

        // Only the newest `limit` candles are returned. The rest was warm-up.
        List<AnalysisPoint> points = new ArrayList<>();
        for (int i = Math.max(0, bars - limit); i < bars; i++) {
            Candle c = candles.get(i);
            int direction = supertrend.direction()[i];
            points.add(new AnalysisPoint(c.timestamp(), c.open(), c.high(), c.low(), c.close(), c.volume(),
                    orNull(sma[i]), orNull(ema[i]), orNull(rsi[i]),
                    orNull(macd.macd()[i]), orNull(macd.signal()[i]), orNull(macd.histogram()[i]),
                    orNull(supertrend.line()[i]), direction == 0 ? null : direction, signals[i]));
        }
        return new AnalysisResult(stockId, interval, settings, unfinishedBarExcluded, points);
    }

    // A candle is complete once its period has ended or the NSE session has closed, whichever comes first.
    // (A daily candle is stamped at midnight India time, but its prices are final at 15:30.)
    static boolean isComplete(Candle candle, Instant now) {
        Instant start = candle.timestamp();
        Instant endByDuration = start.plus(candle.interval().duration());
        Instant sessionClose = start.atZone(IST).toLocalDate().atTime(SESSION_CLOSE).atZone(IST).toInstant();
        Instant end = endByDuration.isBefore(sessionClose) ? endByDuration : sessionClose;
        return !now.isBefore(end);
    }

    private static Double orNull(double value) {
        return Double.isNaN(value) ? null : value;
    }
}