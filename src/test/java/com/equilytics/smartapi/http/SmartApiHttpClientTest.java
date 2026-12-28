package com.equilytics.smartapi.http;

import com.equilytics.smartapi.exception.SmartApiException;
import com.equilytics.smartapi.exception.SmartApiRateLimitException;
import com.equilytics.testsupport.LocalHttpServer;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SmartApiHttpClientTest {

    // the smallest reply type: the three common fields plus one data field
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Reply(boolean status, String message, String errorcode, String data)
            implements SmartApiResponse {
    }

    private static final String OK_REPLY =
            "{\"status\":true,\"message\":\"SUCCESS\",\"errorcode\":\"\",\"data\":\"hello\",\"somethingNew\":1}";

    private LocalHttpServer server;
    private SmartApiHttpClient http;

    @BeforeEach
    void setUp() {
        server = new LocalHttpServer();
        SmartApiConfig config = new SmartApiConfig(server.baseUrl(), "127.0.0.1", "203.0.113.7",
                "aa:bb:cc:dd:ee:ff", Duration.ofSeconds(5));
        http = new SmartApiHttpClient(config, "test-key");
    }

    @AfterEach
    void tearDown() {
        server.close();
    }

    private Reply post(String token) {
        return http.post("/rest/secure/test", Map.of("a", "b"), token, Reply.class);
    }

    @Test
    void post_successfulReply_isParsed_andUnknownFieldsAreIgnored() {
        server.reply(200, OK_REPLY);

        Reply reply = post("jwt-123");

        assertEquals("hello", reply.data());
        assertEquals("SUCCESS", reply.message());
    }

    @Test
    void post_sendsPathBodyApiKeyIdentityHeadersAndBearerToken() {
        server.reply(200, OK_REPLY);

        post("jwt-123");

        assertEquals("/rest/secure/test", server.lastPath());
        assertTrue(server.lastBody().contains("\"a\":\"b\""));
        assertEquals("test-key", server.lastHeader("X-PrivateKey"));
        assertEquals("Bearer jwt-123", server.lastHeader("Authorization"));
        assertEquals("203.0.113.7", server.lastHeader("X-ClientPublicIP"));
        assertTrue(server.lastHeader("Content-Type").startsWith("application/json"));
    }

    @Test
    void post_tokenAlreadyStartingWithBearer_isNotPrefixedTwice() {
        server.reply(200, OK_REPLY);

        post("Bearer jwt-123");

        assertEquals("Bearer jwt-123", server.lastHeader("Authorization"));
    }

    @Test
    void post_withoutToken_sendsNoAuthorizationHeader() {
        server.reply(200, OK_REPLY);

        post(null);

        assertNull(server.lastHeader("Authorization"));
    }

    @Test
    void post_realRateLimitReply_throwsSmartApiRateLimitException() {
        // exactly what Angel One answered in a real run
        server.reply(403, "Access denied because of exceeding access rate");

        SmartApiRateLimitException e = assertThrows(SmartApiRateLimitException.class, () -> post("jwt"));

        assertEquals(403, e.getHttpStatus());
    }

    @Test
    void post_emptyReply_throwsSmartApiException() {
        server.reply(403, "");

        SmartApiException e = assertThrows(SmartApiException.class, () -> post("jwt"));

        assertEquals(403, e.getHttpStatus());
        assertTrue(e.getMessage().contains("Empty reply"));
    }

    @Test
    void post_statusFalse_keepsAngelOnesErrorCode() {
        server.reply(200, "{\"status\":false,\"message\":\"Invalid Token\",\"errorcode\":\"AG8001\",\"data\":null}");

        SmartApiException e = assertThrows(SmartApiException.class, () -> post("jwt"));

        assertEquals("AG8001", e.getErrorCode());
        assertTrue(e.getMessage().contains("Invalid Token"));
    }

    @Test
    void post_rateLimitMessageInsideJson_throwsSmartApiRateLimitException() {
        server.reply(200, "{\"status\":false,\"message\":\"Access denied because of exceeding access rate\","
                + "\"errorcode\":\"AB1019\",\"data\":null}");

        assertThrows(SmartApiRateLimitException.class, () -> post("jwt"));
    }

    @Test
    void post_replyThatIsNotJson_throwsSmartApiException() {
        server.reply(502, "<html><body>Bad gateway</body></html>");

        SmartApiException e = assertThrows(SmartApiException.class, () -> post("jwt"));

        assertEquals(502, e.getHttpStatus());
        assertTrue(e.getMessage().contains("not the expected JSON"));
    }
    @Test
    void upstreamBodyIsNotIncludedInException() {
        server.reply(502, "private-token-example");
        SmartApiException e = assertThrows(SmartApiException.class, () -> post("jwt"));
        assertFalse(e.getMessage().contains("private-token-example"));
    }
}