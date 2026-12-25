package com.equilytics.manual;

import com.equilytics.instrument.StockImporter;
import com.equilytics.marketdata.entity.Candle;
import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.marketdata.repository.InMemoryCandleRepository;
import com.equilytics.marketdata.service.MarketDataService;
import com.equilytics.marketdata.service.MarketDataSyncService;
import com.equilytics.smartapi.auth.SmartApiAuthClient;
import com.equilytics.smartapi.auth.SmartApiCredentials;
import com.equilytics.smartapi.auth.SmartApiSessionManager;
import com.equilytics.smartapi.auth.TotpGenerator;
import com.equilytics.smartapi.exception.SmartApiException;
import com.equilytics.smartapi.historical.SmartApiCandleProvider;
import com.equilytics.smartapi.historical.SmartApiHistoricalClient;
import com.equilytics.smartapi.http.RequestThrottle;
import com.equilytics.smartapi.http.SmartApiConfig;
import com.equilytics.smartapi.http.SmartApiHttpClient;
import com.equilytics.smartapi.ScripMasterReader;
import com.equilytics.smartapi.quote.SmartApiQuote;
import com.equilytics.smartapi.quote.SmartApiQuoteClient;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.repository.InMemoryStockRepository;
import com.equilytics.stock.service.StockService;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

// Temporary runner: fetches REAL data from Angel One and stores it, using the same classes
// the application will use. Run it with the environment variables set (see SmartApiLoginApp).
public class SmartApiDataApp {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    public static void main(String[] args) {
        Clock clock = Clock.systemUTC();

        // 1. Stocks with their symbol tokens, from the scrip master file
        StockService stockService = new StockService(new InMemoryStockRepository());
        new StockImporter(stockService).importStocks(
                new ScripMasterReader().readNseEquities(Path.of("data/OpenAPIScripMaster.json")));
        Stock reliance = stockService.getStockBySymbolAndExchange("RELIANCE", Stock.Exchange.NSE);
        System.out.println("Stock: " + reliance);

        // 2. SmartAPI plumbing: login happens automatically on the first call
        SmartApiCredentials credentials = SmartApiCredentials.fromEnvironment();
        SmartApiHttpClient http = new SmartApiHttpClient(SmartApiConfig.fromEnvironment(), credentials.apiKey());
        SmartApiAuthClient auth = new SmartApiAuthClient(http, credentials, new TotpGenerator(clock), clock);
        SmartApiSessionManager sessions = new SmartApiSessionManager(auth::login, clock);

        // 3. Login now, so a login problem stops the run here with a clear message
        System.out.println("\nLogin OK: " + sessions.getSession());

        // 4. Real-time quote. Live data only exists while the market is open, so a failure
        //    here is printed and the historical part still runs.
        System.out.println("\n--- Live quote ---");
        try {
            SmartApiQuote quote = new SmartApiQuoteClient(http, sessions)
                    .getQuote("NSE", reliance.getSymbolToken());
            System.out.println(quote);
        } catch (SmartApiException e) {
            System.out.println("No live quote: " + e.getMessage());
        }

        // 5. Historical candles, through the same classes the application will use
        SmartApiCandleProvider provider = new SmartApiCandleProvider(
                new SmartApiHistoricalClient(http, sessions),
                new RequestThrottle(Duration.ofMillis(1500)),
                List.of(Duration.ofSeconds(1), Duration.ofSeconds(2), Duration.ofSeconds(4)));
        MarketDataService marketData = new MarketDataService(new InMemoryCandleRepository(), stockService);
        MarketDataSyncService sync = new MarketDataSyncService(stockService, marketData, provider, clock);

        System.out.println("\n--- Daily candles, last 365 days ---");
        int first = sync.syncStock(reliance.getId(), CandleInterval.ONE_DAY, Duration.ofDays(365));
        System.out.println("Fetched and saved: " + first);
        printLast(marketData.getCandles(reliance.getId(), CandleInterval.ONE_DAY, Instant.EPOCH, clock.instant()), 8);

        System.out.println("\n--- Same sync again: should only re-fetch the newest bar(s) ---");
        int second = sync.syncStock(reliance.getId(), CandleInterval.ONE_DAY, Duration.ofDays(365));
        System.out.println("Fetched and saved: " + second);

        System.out.println("\n--- Hourly candles, last 800 days (needs several requests) ---");
        int hourly = sync.syncStock(reliance.getId(), CandleInterval.ONE_HOUR, Duration.ofDays(800));
        List<Candle> hourlyCandles = marketData.getCandles(
                reliance.getId(), CandleInterval.ONE_HOUR, Instant.EPOCH, clock.instant());
        System.out.println("Fetched and saved: " + hourly);
        if (!hourlyCandles.isEmpty()) {
            System.out.println("From " + hourlyCandles.get(0).timestamp().atZone(IST).toLocalDateTime()
                    + " to " + hourlyCandles.get(hourlyCandles.size() - 1).timestamp().atZone(IST).toLocalDateTime());
        }
    }

    private static void printLast(List<Candle> candles, int count) {
        System.out.println("Stored: " + candles.size() + " candles. Last " + Math.min(count, candles.size()) + ":");
        for (Candle c : candles.subList(Math.max(0, candles.size() - count), candles.size())) {
            System.out.println("  " + c.timestamp().atZone(IST).toLocalDateTime()
                    + "  O=" + c.open() + "  H=" + c.high() + "  L=" + c.low()
                    + "  C=" + c.close() + "  V=" + c.volume());
        }
    }
}