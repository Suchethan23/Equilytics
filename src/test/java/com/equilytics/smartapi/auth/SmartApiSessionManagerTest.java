package com.equilytics.smartapi.auth;

import com.equilytics.smartapi.exception.SmartApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SmartApiSessionManagerTest {

    // a clock the test can move forward
    private static class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-18T04:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private MutableClock clock;
    private int logins;
    private SmartApiSessionManager manager;

    @BeforeEach
    void setUp() {
        clock = new MutableClock();
        logins = 0;
        // every login produces a new token: jwt-1, jwt-2, ...
        manager = new SmartApiSessionManager(
                () -> new SmartApiSession("jwt-" + (++logins), "refresh", "feed", clock.instant()),
                clock);
    }

    @Test
    void getSession_logsInOnce_andReusesTheSession() {
        manager.getSession();
        manager.getSession();

        assertEquals(1, logins);
    }

    @Test
    void getSession_afterTwentyHours_logsInAgain() {
        manager.getSession();
        clock.advance(Duration.ofHours(21));

        assertEquals("jwt-2", manager.getSession().jwtToken());
    }

    @Test
    void withToken_passesTheCurrentTokenToTheCall() {
        String used = manager.withToken(token -> token);

        assertEquals("jwt-1", used);
    }

    @Test
    void withToken_tokenRejected_logsInAgainAndRetriesOnce() {
        List<String> tokensUsed = new ArrayList<>();

        String result = manager.withToken(token -> {
            tokensUsed.add(token);
            if (token.equals("jwt-1")) {
                throw new SmartApiException("Invalid Token", 200, "AG8001");
            }
            return "ok";
        });

        assertEquals("ok", result);
        assertEquals(List.of("jwt-1", "jwt-2"), tokensUsed);
        assertEquals(2, logins);
    }

    @Test
    void withToken_otherError_isNotRetried() {
        List<String> tokensUsed = new ArrayList<>();

        assertThrows(SmartApiException.class, () -> manager.withToken(token -> {
            tokensUsed.add(token);
            throw new SmartApiException("Something else", 200, "AB1004");
        }));

        assertEquals(1, tokensUsed.size());
        assertEquals(1, logins);
    }

    @Test
    void withToken_errorWithoutCode_isNotRetried() {
        assertThrows(SmartApiException.class, () -> manager.withToken(token -> {
            throw new SmartApiException("Could not reach Angel One");
        }));

        assertEquals(1, logins);
    }

    @Test
    void withToken_secondAttemptAlsoRejected_isPassedOn() {
        List<String> tokensUsed = new ArrayList<>();

        assertThrows(SmartApiException.class, () -> manager.withToken(token -> {
            tokensUsed.add(token);
            throw new SmartApiException("Invalid Token", 200, "AG8001");
        }));

        assertEquals(2, tokensUsed.size());   // tried twice, never a third time
        assertEquals(2, logins);
    }
    @Test
    void failedLoginIsNotRepeatedDuringCooldown() {
        manager = new SmartApiSessionManager(() -> {
            logins++;
            throw new com.equilytics.smartapi.exception.SmartApiAuthException("test failure");
        }, clock);
        assertThrows(com.equilytics.smartapi.exception.SmartApiAuthException.class,manager::getSession);
        assertThrows(com.equilytics.smartapi.exception.SmartApiAuthException.class,manager::getSession);
        assertEquals(1,logins);
        clock.advance(Duration.ofMinutes(31));
        assertThrows(com.equilytics.smartapi.exception.SmartApiAuthException.class,manager::getSession);
        assertEquals(2,logins);
    }
}