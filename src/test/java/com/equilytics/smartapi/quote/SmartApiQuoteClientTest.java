package com.equilytics.smartapi.quote;

import com.equilytics.smartapi.auth.SmartApiSession;
import com.equilytics.smartapi.auth.SmartApiSessionManager;
import com.equilytics.smartapi.exception.SmartApiException;
import com.equilytics.smartapi.http.SmartApiConfig;
import com.equilytics.smartapi.http.SmartApiHttpClient;
import com.equilytics.testsupport.LocalHttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class SmartApiQuoteClientTest {

    // A real reply from Angel One (Reliance, 24 Dec 2026), without the "depth" part.
    private static final String REAL_REPLY = "{\"status\":true,\"message\":\"SUCCESS\",\"errorcode\":\"\","
            + "\"data\":{\"fetched\":[{\"exchange\":\"NSE\",\"tradingSymbol\":\"RELIANCE-EQ\","
            + "\"symbolToken\":\"2885\",\"ltp\":1225.2,\"open\":1235.0,\"high\":1235.6,\"low\":1223.0,"
            + "\"close\":1235.0,\"lastTradeQty\":40,\"exchFeedTime\":\"24-Dec-2026 14:31:31\","
            + "\"exchTradeTime\":\"24-Dec-2026 14:31:28\",\"netChange\":-9.8,\"percentChange\":-0.79,"
            + "\"avgPrice\":1227.8,\"tradeVolume\":5632455,\"opnInterest\":505681000,\"lowerCircuit\":1111.5,"
            + "\"upperCircuit\":1358.5,\"totBuyQuan\":532184,\"totSellQuan\":670219,"
            + "\"referenceLimitPrice\":0.0,\"52WeekLow\":1152.2,\"52WeekHigh\":1611.8}],\"unfetched\":[]}}";

    private LocalHttpServer server;
    private SmartApiQuoteClient client;

    @BeforeEach
    void setUp() {
        server = new LocalHttpServer();
        Clock clock = Clock.fixed(Instant.parse("2026-12-24T09:00:00Z"), ZoneOffset.UTC);
        SmartApiHttpClient http = new SmartApiHttpClient(
                new SmartApiConfig(server.baseUrl(), "127.0.0.1", "127.0.0.1", "00:00:00:00:00:00",
                        Duration.ofSeconds(5)),
                "test-key");
        SmartApiSessionManager sessions = new SmartApiSessionManager(
                () -> new SmartApiSession("jwt-test", "refresh", "feed", clock.instant()), clock);
        client = new SmartApiQuoteClient(http, sessions);
    }

    @AfterEach
    void tearDown() {
        server.close();
    }

    private static void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    @Test
    void getQuote_realReply_fillsTheFields() {
        server.reply(200, REAL_REPLY);

        SmartApiQuote quote = client.getQuote("NSE", "2885");

        assertEquals("NSE", quote.exchange());
        assertEquals("RELIANCE-EQ", quote.tradingSymbol());
        assertEquals("2885", quote.symbolToken());
        assertDecimal("1225.2", quote.ltp());
        assertDecimal("1235.0", quote.open());
        assertDecimal("1235.6", quote.high());
        assertDecimal("1223.0", quote.low());
        assertDecimal("1235.0", quote.previousClose());   // Angel One calls it "close"
        assertDecimal("-0.79", quote.percentChange());
        assertDecimal("5632455", quote.tradeVolume());
        assertEquals("24-Dec-2026 14:31:31", quote.exchFeedTime());
    }

    @Test
    void getQuote_asksForFullModeAndTheGivenExchangeAndToken() {
        server.reply(200, REAL_REPLY);

        client.getQuote("NSE", "2885");

        assertEquals("/rest/secure/angelbroking/market/v1/quote", server.lastPath());
        assertTrue(server.lastBody().contains("\"mode\":\"FULL\""));
        assertTrue(server.lastBody().contains("\"NSE\":[\"2885\"]"));
        assertEquals("Bearer jwt-test", server.lastHeader("Authorization"));
    }

    @Test
    void getQuote_tokenNotFetched_throwsWithTheReason() {
        server.reply(200, "{\"status\":true,\"message\":\"SUCCESS\",\"errorcode\":\"\",\"data\":{\"fetched\":[],"
                + "\"unfetched\":[{\"exchange\":\"NSE\",\"symbolToken\":\"2885\",\"message\":\"Market closed\","
                + "\"errorCode\":\"X\"}]}}");

        SmartApiException e = assertThrows(SmartApiException.class, () -> client.getQuote("NSE", "2885"));

        assertTrue(e.getMessage().contains("Market closed"));
    }
}