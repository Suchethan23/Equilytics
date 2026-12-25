package com.equilytics.smartapi.historical;

import com.equilytics.marketdata.entity.CandleInterval;
import com.equilytics.smartapi.auth.SmartApiSession;
import com.equilytics.smartapi.auth.SmartApiSessionManager;
import com.equilytics.smartapi.exception.SmartApiException;
import com.equilytics.smartapi.http.SmartApiConfig;
import com.equilytics.smartapi.http.SmartApiHttpClient;
import com.equilytics.testsupport.LocalHttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SmartApiHistoricalClientTest {

    private LocalHttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void parseTimestamp_realFormat_withColonInTheOffset() {
        // Angel One's real format: "+05:30". Midnight in India is 18:30 UTC the day before.
        assertEquals(Instant.parse("2025-12-23T18:30:00Z"),
                SmartApiHistoricalClient.parseTimestamp("2025-12-24T00:00:00+05:30"));
    }

    @Test
    void parseTimestamp_offsetWithoutColon_alsoWorks() {
        assertEquals(Instant.parse("2025-12-23T18:30:00Z"),
                SmartApiHistoricalClient.parseTimestamp("2025-12-24T00:00:00+0530"));
    }

    @Test
    void parseRows_realRows_areConvertedToTypedValues() {
        // the first two rows of a real daily reply; JSON parsing gives Double for prices, Integer for volume
        List<List<Object>> data = List.of(
                List.<Object>of("2025-12-24T00:00:00+05:30", 1572.7, 1575.7, 1553.6, 1558.2, 8815745),
                List.<Object>of("2025-12-26T00:00:00+05:30", 1554.7, 1561.0, 1554.3, 1559.2, 2311495L));

        List<SmartApiCandleRow> rows = SmartApiHistoricalClient.parseRows(data);

        assertEquals(2, rows.size());
        SmartApiCandleRow first = rows.get(0);
        assertEquals(Instant.parse("2025-12-23T18:30:00Z"), first.timestamp());
        assertEquals(0, new BigDecimal("1572.7").compareTo(first.open()));
        assertEquals(0, new BigDecimal("1575.7").compareTo(first.high()));
        assertEquals(0, new BigDecimal("1553.6").compareTo(first.low()));
        assertEquals(0, new BigDecimal("1558.2").compareTo(first.close()));
        assertEquals(8815745L, first.volume());
        assertEquals(2311495L, rows.get(1).volume());
    }

    @Test
    void parseRows_noData_isEmpty() {
        assertTrue(SmartApiHistoricalClient.parseRows(null).isEmpty());
        assertTrue(SmartApiHistoricalClient.parseRows(List.of()).isEmpty());
    }

    @Test
    void parseRows_unreadableRow_throwsWithTheRowInTheMessage() {
        List<List<Object>> data = List.of(List.<Object>of("not a date", 1.0, 2.0, 3.0, 4.0, 5));

        SmartApiException e = assertThrows(SmartApiException.class, () -> SmartApiHistoricalClient.parseRows(data));

        assertTrue(e.getMessage().contains("not a date"));
    }

    @Test
    void formatDate_usesIndianTime() {
        // 09:01:30 UTC is 14:31 in India
        assertEquals("2026-12-24 14:31", SmartApiHistoricalClient.formatDate(Instant.parse("2026-12-24T09:01:30Z")));
    }

    @Test
    void apiName_isTheSameAsTheEnumNameForEveryInterval() {
        for (CandleInterval interval : CandleInterval.values()) {
            assertEquals(interval.name(), SmartApiHistoricalClient.apiName(interval));
        }
    }

    @Test
    void fetch_sendsFormattedDatesAndParsesTheReply() {
        server = new LocalHttpServer();
        server.reply(200, "{\"status\":true,\"message\":\"SUCCESS\",\"errorcode\":\"\",\"data\":["
                + "[\"2026-12-23T00:00:00+05:30\",1235.0,1235.8,1223.4,1235.0,6463204],"
                + "[\"2026-12-24T00:00:00+05:30\",1235.0,1235.6,1223.0,1225.0,5632455]]}");
        Clock clock = Clock.fixed(Instant.parse("2026-12-24T09:00:00Z"), ZoneOffset.UTC);
        SmartApiHttpClient http = new SmartApiHttpClient(
                new SmartApiConfig(server.baseUrl(), "127.0.0.1", "127.0.0.1", "00:00:00:00:00:00",
                        Duration.ofSeconds(5)),
                "test-key");
        SmartApiSessionManager sessions = new SmartApiSessionManager(
                () -> new SmartApiSession("jwt-test", "refresh", "feed", clock.instant()), clock);

        List<SmartApiCandleRow> rows = new SmartApiHistoricalClient(http, sessions).fetch(
                "NSE", "2885", CandleInterval.ONE_DAY,
                Instant.parse("2026-12-22T18:30:00Z"), Instant.parse("2026-12-24T09:01:30Z"));

        assertEquals(2, rows.size());
        assertEquals(Instant.parse("2026-12-23T18:30:00Z"), rows.get(1).timestamp());
        assertEquals("/rest/secure/angelbroking/historical/v1/getCandleData", server.lastPath());
        String sent = server.lastBody();
        assertTrue(sent.contains("\"exchange\":\"NSE\""));
        assertTrue(sent.contains("\"symboltoken\":\"2885\""));
        assertTrue(sent.contains("\"interval\":\"ONE_DAY\""));
        assertTrue(sent.contains("\"fromdate\":\"2026-12-23 00:00\""));
        assertTrue(sent.contains("\"todate\":\"2026-12-24 14:31\""));
    }
}