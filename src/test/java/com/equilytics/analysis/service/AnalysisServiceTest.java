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
import com.equilytics.common.exception.StockNotFoundException;
import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.marketdata.repository.InMemoryCandleRepository;
import com.equilytics.marketdata.service.MarketDataService;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.repository.InMemoryStockRepository;
import com.equilytics.stock.service.StockService;
import com.equilytics.testsupport.SupertrendFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static com.equilytics.marketdata.entity.CandleInterval.ONE_DAY;
import static com.equilytics.marketdata.entity.CandleInterval.ONE_HOUR;
import static org.junit.jupiter.api.Assertions.*;

class AnalysisServiceTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final LocalDate FIRST_DAY = LocalDate.of(2026, 1, 1);

    private MarketDataService marketData;
    private Long stockId;

    @BeforeEach
    void setUp() {
        StockService stockService = new StockService(new InMemoryStockRepository());
        marketData = new MarketDataService(new InMemoryCandleRepository(), stockService);
        stockId = stockService.createStock("RELIANCE", "Reliance", Stock.Exchange.NSE, null, null).getId();
    }

    // ---------------------------------------------------------------- helpers

    private static Instant midnightIst(LocalDate day) {
        return day.atStartOfDay(IST).toInstant();
    }

    private static Instant istTime(LocalDate day, int hour, int minute) {
        return day.atTime(hour, minute).atZone(IST).toInstant();
    }

    private AnalysisService serviceAt(Instant now) {
        return new AnalysisService(marketData, Clock.fixed(now, ZoneOffset.UTC));
    }

    // a clock far after every candle used in the tests, so every candle counts as complete
    private AnalysisService serviceAfterEverything() {
        return serviceAt(istTime(FIRST_DAY.plusDays(3000), 18, 0));
    }

    private Candle candle(CandleInterval interval, Instant timestamp, double open, double high, double low,
                          double close) {
        return new Candle(stockId, interval, timestamp, BigDecimal.valueOf(open), BigDecimal.valueOf(high),
                BigDecimal.valueOf(low), BigDecimal.valueOf(close), 1000);
    }

    // one daily candle per calendar day from FIRST_DAY, open = close
    private void storeDaily(SupertrendFixtures.Bars bars) {
        List<Candle> candles = new ArrayList<>();
        for (int i = 0; i < bars.close().length; i++) {
            double close = bars.close()[i];
            candles.add(candle(ONE_DAY, midnightIst(FIRST_DAY.plusDays(i)), close, bars.high()[i],
                    bars.low()[i], close));
        }
        marketData.saveCandles(stockId, ONE_DAY, candles);
    }

    private void storeDailyCandle(LocalDate day, double price) {
        marketData.saveCandles(stockId, ONE_DAY, List.of(
                candle(ONE_DAY, midnightIst(day), price, price + 1, price - 1, price)));
    }

    private Candle dailyCandle(LocalDate day) {
        return candle(ONE_DAY, midnightIst(day), 10, 11, 9, 10);
    }

    private Candle hourlyCandle(LocalDate day, int hour, int minute) {
        return candle(ONE_HOUR, istTime(day, hour, minute), 10, 11, 9, 10);
    }

    // expected NaN means the point must hold null
    private static void assertMatches(double[] expected, List<AnalysisPoint> points,
                                      Function<AnalysisPoint, Double> field) {
        assertEquals(expected.length, points.size());
        for (int i = 0; i < expected.length; i++) {
            Double actual = field.apply(points.get(i));
            if (Double.isNaN(expected[i])) {
                assertNull(actual);
            } else {
                assertNotNull(actual);
                assertEquals(expected[i], actual.doubleValue(), 1e-9);
            }
        }
    }

    private static void assertSameValue(Double expected, Double actual) {
        if (expected == null || actual == null) {
            assertNull(expected);
            assertNull(actual);
        } else {
            assertEquals(expected.doubleValue(), actual.doubleValue(), 1e-6);
        }
    }

    // ---------------------------------------------------------------- the values

    @Test
    void analyze_sixtyBarSeries_defaultSettings_signalsAndSupertrend() {
        storeDaily(SupertrendFixtures.sixtyBars());

        AnalysisResult result = serviceAfterEverything().analyze(stockId, ONE_DAY, 100, AnalysisSettings.defaults());

        List<AnalysisPoint> points = result.points();
        assertEquals(60, points.size());   // 100 asked for, but only 60 are stored
        for (int i = 0; i < points.size(); i++) {
            Signal expected = switch (i) {
                case 15, 46 -> Signal.BUY;
                case 24 -> Signal.SELL;
                default -> Signal.NONE;
            };
            assertEquals(expected, points.get(i).supertrendSignal());
        }
        int[] indexes = {9, 15, 24, 46, 59};
        double[] expectedLine = {121.9500, 113.4354, 127.6646, 89.9495, 109.5558};
        int[] expectedDirection = {-1, 1, -1, 1, 1};
        for (int k = 0; k < indexes.length; k++) {
            assertEquals(expectedLine[k], points.get(indexes[k]).supertrend().doubleValue(), 1e-4);
            assertEquals(expectedDirection[k], points.get(indexes[k]).supertrendDirection().intValue());
        }
    }

    @Test
    void analyze_firstPoint_hasNoIndicatorValues() {
        storeDaily(SupertrendFixtures.sixtyBars());

        AnalysisPoint first = serviceAfterEverything()
                .analyze(stockId, ONE_DAY, 60, AnalysisSettings.defaults()).points().get(0);

        assertNull(first.sma());
        assertNull(first.ema());
        assertNull(first.rsi());
        assertNull(first.macd());
        assertNull(first.macdSignal());
        assertNull(first.macdHistogram());
        assertNull(first.supertrend());
        assertNull(first.supertrendDirection());
        assertEquals(Signal.NONE, first.supertrendSignal());
    }

    @Test
    void analyze_values_matchTheIndicatorClasses_withTheGivenSettings() {
        SupertrendFixtures.Bars bars = SupertrendFixtures.sixtyBars();
        storeDaily(bars);
        // deliberately not the defaults, so a mixed-up setting shows
        AnalysisSettings settings = new AnalysisSettings(5, 8, 6, 3, 7, 4, 5, 2.0);

        List<AnalysisPoint> points = serviceAfterEverything().analyze(stockId, ONE_DAY, 60, settings).points();

        assertMatches(Sma.calculate(bars.close(), 5), points, AnalysisPoint::sma);
        assertMatches(Ema.calculate(bars.close(), 8), points, AnalysisPoint::ema);
        assertMatches(Rsi.calculate(bars.close(), 6), points, AnalysisPoint::rsi);
        MacdResult macd = Macd.calculate(bars.close(), 3, 7, 4);
        assertMatches(macd.macd(), points, AnalysisPoint::macd);
        assertMatches(macd.signal(), points, AnalysisPoint::macdSignal);
        assertMatches(macd.histogram(), points, AnalysisPoint::macdHistogram);
        SupertrendResult supertrend = Supertrend.calculate(bars.high(), bars.low(), bars.close(), 5, 2.0);
        assertMatches(supertrend.line(), points, AnalysisPoint::supertrend);
        Signal[] signals = SupertrendStrategy.signals(supertrend);
        for (int i = 0; i < points.size(); i++) {
            assertEquals(signals[i], points.get(i).supertrendSignal());
            Integer direction = points.get(i).supertrendDirection();
            assertEquals(supertrend.direction()[i], direction == null ? 0 : direction.intValue());
        }
    }

    @Test
    void analyze_pointsCarryTheCandleItself() {
        SupertrendFixtures.Bars bars = SupertrendFixtures.sixtyBars();
        storeDaily(bars);

        List<AnalysisPoint> points = serviceAfterEverything()
                .analyze(stockId, ONE_DAY, 60, AnalysisSettings.defaults()).points();

        AnalysisPoint last = points.get(59);
        assertEquals(midnightIst(FIRST_DAY.plusDays(59)), last.timestamp());
        assertEquals(0, BigDecimal.valueOf(bars.close()[59]).compareTo(last.close()));
        assertEquals(0, BigDecimal.valueOf(bars.high()[59]).compareTo(last.high()));
        assertEquals(0, BigDecimal.valueOf(bars.low()[59]).compareTo(last.low()));
        assertEquals(1000, last.volume());
    }

    // ---------------------------------------------------------------- limit and warm-up

    @Test
    void analyze_limitSmallerThanStored_returnsTheNewestCandles() {
        storeDaily(SupertrendFixtures.sixtyBars());
        AnalysisService service = serviceAfterEverything();

        List<AnalysisPoint> ten = service.analyze(stockId, ONE_DAY, 10, AnalysisSettings.defaults()).points();
        List<AnalysisPoint> all = service.analyze(stockId, ONE_DAY, 60, AnalysisSettings.defaults()).points();

        assertEquals(10, ten.size());
        assertEquals(all.get(50).timestamp(), ten.get(0).timestamp());
        assertEquals(all.get(59).timestamp(), ten.get(9).timestamp());
    }

    @Test
    void analyze_warmUp_valuesOfTheSameCandlesDoNotDependOnTheLimit() {
        storeDaily(SupertrendFixtures.randomBars(800, 11));
        AnalysisService service = serviceAfterEverything();

        List<AnalysisPoint> small = service.analyze(stockId, ONE_DAY, 30, AnalysisSettings.defaults()).points();
        List<AnalysisPoint> large = service.analyze(stockId, ONE_DAY, 100, AnalysisSettings.defaults()).points();

        assertEquals(30, small.size());
        List<AnalysisPoint> sameCandles = large.subList(70, 100);
        for (int i = 0; i < 30; i++) {
            AnalysisPoint a = small.get(i);
            AnalysisPoint b = sameCandles.get(i);
            assertEquals(b.timestamp(), a.timestamp());
            assertSameValue(b.sma(), a.sma());
            assertSameValue(b.ema(), a.ema());
            assertSameValue(b.rsi(), a.rsi());
            assertSameValue(b.macd(), a.macd());
            assertSameValue(b.macdSignal(), a.macdSignal());
            assertSameValue(b.macdHistogram(), a.macdHistogram());
            assertSameValue(b.supertrend(), a.supertrend());
            assertEquals(b.supertrendDirection(), a.supertrendDirection());
            assertEquals(b.supertrendSignal(), a.supertrendSignal());
        }
    }

    @Test
    void analyze_warmUp_makesIndicatorsAvailableEvenForASmallLimit() {
        storeDaily(SupertrendFixtures.randomBars(800, 11));

        AnalysisPoint onlyPoint = serviceAfterEverything()
                .analyze(stockId, ONE_DAY, 1, AnalysisSettings.defaults()).points().get(0);

        // the MACD signal line needs 34 candles: they come from the warm-up history, not from the limit
        assertNotNull(onlyPoint.macdSignal());
        assertNotNull(onlyPoint.rsi());
        assertNotNull(onlyPoint.supertrend());
    }

    @Test
    void analyze_fewerCandlesThanTheIndicatorsNeed_valuesAreNull() {
        for (int i = 0; i < 5; i++) {
            storeDailyCandle(FIRST_DAY.plusDays(i), 100 + i);
        }

        AnalysisPoint last = serviceAfterEverything()
                .analyze(stockId, ONE_DAY, 5, AnalysisSettings.defaults()).points().get(4);

        assertNull(last.sma());    // needs 20 candles
        assertNull(last.rsi());    // needs 15
        assertNull(last.macd());   // needs 26
    }

    @Test
    void analyze_customSettings_areUsed() {
        double[] closes = {10, 12, 14, 16, 18, 20};
        for (int i = 0; i < closes.length; i++) {
            storeDailyCandle(FIRST_DAY.plusDays(i), closes[i]);
        }
        AnalysisSettings settings = new AnalysisSettings(3, 3, 14, 12, 26, 9, 10, 3.0);

        List<AnalysisPoint> points = serviceAfterEverything().analyze(stockId, ONE_DAY, 6, settings).points();

        assertNull(points.get(1).sma());
        assertEquals(12.0, points.get(2).sma().doubleValue(), 1e-9);   // (10 + 12 + 14) / 3
        assertEquals(18.0, points.get(5).sma().doubleValue(), 1e-9);   // (16 + 18 + 20) / 3
    }

    // ---------------------------------------------------------------- the unfinished candle

    @Test
    void analyze_dailyCandleOfToday_isExcludedUntilTheSessionCloses() {
        LocalDate friday = LocalDate.of(2026, 12, 18);
        LocalDate monday = LocalDate.of(2026, 12, 21);
        LocalDate tuesday = LocalDate.of(2026, 12, 22);
        LocalDate thursday = LocalDate.of(2026, 12, 24);
        for (LocalDate day : List.of(friday, monday, tuesday, thursday)) {
            storeDailyCandle(day, 100);
        }

        for (int[] time : new int[][]{{11, 0}, {15, 29}}) {
            AnalysisResult result = serviceAt(istTime(thursday, time[0], time[1]))
                    .analyze(stockId, ONE_DAY, 10, AnalysisSettings.defaults());
            assertEquals(3, result.points().size());
            assertEquals(midnightIst(tuesday), result.points().get(2).timestamp());
            assertTrue(result.unfinishedBarExcluded());
        }
        for (int[] time : new int[][]{{15, 30}, {20, 0}}) {
            AnalysisResult result = serviceAt(istTime(thursday, time[0], time[1]))
                    .analyze(stockId, ONE_DAY, 10, AnalysisSettings.defaults());
            assertEquals(4, result.points().size());
            assertEquals(midnightIst(thursday), result.points().get(3).timestamp());
            assertFalse(result.unfinishedBarExcluded());
        }
    }

    @Test
    void analyze_hourlyCandles_useTheirOwnBarLength() {
        LocalDate day = LocalDate.of(2026, 12, 24);
        List<Candle> morning = new ArrayList<>();
        for (int[] bar : new int[][]{{9, 15}, {10, 15}, {11, 15}, {12, 15}, {13, 15}, {14, 15}}) {
            morning.add(hourlyCandle(day, bar[0], bar[1]));
        }
        marketData.saveCandles(stockId, ONE_HOUR, morning);

        // 14:45: the 14:15 bar is still running (it ends at 15:15)
        assertEquals(5, serviceAt(istTime(day, 14, 45))
                .analyze(stockId, ONE_HOUR, 10, AnalysisSettings.defaults()).points().size());

        // the 15:15 bar starts; it is the last of the day and ends at the 15:30 close, not at 16:15
        marketData.saveCandles(stockId, ONE_HOUR, List.of(hourlyCandle(day, 15, 15)));
        assertEquals(6, serviceAt(istTime(day, 15, 29))
                .analyze(stockId, ONE_HOUR, 10, AnalysisSettings.defaults()).points().size());
        assertEquals(7, serviceAt(istTime(day, 15, 30))
                .analyze(stockId, ONE_HOUR, 10, AnalysisSettings.defaults()).points().size());
    }

    @Test
    void analyze_onlyCandleIsUnfinished_returnsNoPointsAndSaysSo() {
        LocalDate thursday = LocalDate.of(2026, 12, 24);
        storeDailyCandle(thursday, 100);

        AnalysisResult result = serviceAt(istTime(thursday, 11, 0))
                .analyze(stockId, ONE_DAY, 10, AnalysisSettings.defaults());

        assertEquals(0, result.points().size());
        assertTrue(result.unfinishedBarExcluded());
    }

    // ---------------------------------------------------------------- isComplete

    @Test
    void isComplete_dailyCandle_completeAtTheSessionClose() {
        LocalDate day = LocalDate.of(2026, 12, 24);
        Candle candle = dailyCandle(day);

        assertFalse(AnalysisService.isComplete(candle, istTime(day, 9, 15)));
        assertFalse(AnalysisService.isComplete(candle, istTime(day, 15, 29)));
        assertTrue(AnalysisService.isComplete(candle, istTime(day, 15, 30)));
        assertTrue(AnalysisService.isComplete(candle, istTime(day, 18, 0)));
        assertTrue(AnalysisService.isComplete(candle, istTime(day.plusDays(1), 9, 0)));
    }

    @Test
    void isComplete_hourlyCandle_completeWhenTheHourEnds() {
        LocalDate day = LocalDate.of(2026, 12, 24);
        Candle candle = hourlyCandle(day, 9, 15);

        assertFalse(AnalysisService.isComplete(candle, istTime(day, 10, 14)));
        assertTrue(AnalysisService.isComplete(candle, istTime(day, 10, 15)));
    }

    @Test
    void isComplete_lastHourlyCandleOfTheDay_endsAtTheSessionClose() {
        LocalDate day = LocalDate.of(2026, 12, 24);
        Candle candle = hourlyCandle(day, 15, 15);

        assertFalse(AnalysisService.isComplete(candle, istTime(day, 15, 29)));
        assertTrue(AnalysisService.isComplete(candle, istTime(day, 15, 30)));
    }

    // ---------------------------------------------------------------- edges and errors

    @Test
    void analyze_stockWithoutCandles_returnsNoPoints() {
        AnalysisResult result = serviceAfterEverything().analyze(stockId, ONE_DAY, 50, AnalysisSettings.defaults());

        assertEquals(0, result.points().size());
        assertFalse(result.unfinishedBarExcluded());
    }

    @Test
    void analyze_resultRepeatsTheRequest() {
        AnalysisSettings settings = AnalysisSettings.defaults();

        AnalysisResult result = serviceAfterEverything().analyze(stockId, ONE_DAY, 50, settings);

        assertEquals(stockId, result.stockId());
        assertEquals(ONE_DAY, result.interval());
        assertEquals(settings, result.settings());
    }

    @Test
    void analyze_unknownStock_throwsStockNotFoundException() {
        assertThrows(StockNotFoundException.class, () ->
                serviceAfterEverything().analyze(999L, ONE_DAY, 50, AnalysisSettings.defaults()));
    }

    @Test
    void analyze_nullArguments_throw() {
        AnalysisService service = serviceAfterEverything();

        assertThrows(IllegalArgumentException.class, () ->
                service.analyze(null, ONE_DAY, 50, AnalysisSettings.defaults()));
        assertThrows(IllegalArgumentException.class, () ->
                service.analyze(stockId, null, 50, AnalysisSettings.defaults()));
        assertThrows(IllegalArgumentException.class, () -> service.analyze(stockId, ONE_DAY, 50, null));
    }

    @Test
    void analyze_limitOutsideTheAllowedRange_throws() {
        AnalysisService service = serviceAfterEverything();

        assertThrows(IllegalArgumentException.class, () ->
                service.analyze(stockId, ONE_DAY, 0, AnalysisSettings.defaults()));
        assertThrows(IllegalArgumentException.class, () ->
                service.analyze(stockId, ONE_DAY, AnalysisService.MAX_LIMIT + 1, AnalysisSettings.defaults()));
    }
}