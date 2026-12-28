package com.equilytics.smartapi.auth;

import com.equilytics.smartapi.exception.SmartApiException;

import java.time.Clock;
import java.time.Duration;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

// Keeps one logged-in session and renews it when needed, so no other class has to think about login.
public class SmartApiSessionManager {

    // A token is valid for about 24 hours. Renew well before that.
    private static final Duration MAX_AGE = Duration.ofHours(20);

    // Error codes that mean "your token is no longer valid" (from memory of Angel One's Error Codes list).
    // If a real expired-token reply shows a different code, add it here.
    private static final Set<String> SESSION_ERROR_CODES = Set.of("AG8001", "AG8002", "AG8003");

    private final Supplier<SmartApiSession> loginAction;
    private final Clock clock;
    private java.time.Instant loginBlockedUntil = java.time.Instant.MIN;
    private SmartApiSession session;   // guarded by "this"

    public SmartApiSessionManager(Supplier<SmartApiSession> loginAction, Clock clock) {
        this.loginAction = loginAction;
        this.clock = clock;
    }

    // The current session, logging in first if there is none or it is getting old.
    public synchronized SmartApiSession getSession() {
        if (session == null || isTooOld(session)) {
            if (clock.instant().isBefore(loginBlockedUntil)) {
                throw new com.equilytics.smartapi.exception.SmartApiAuthException("Provider login temporarily paused");
            }
            try { session = loginAction.get(); }
            catch (com.equilytics.smartapi.exception.SmartApiAuthException ex) {
                loginBlockedUntil = clock.instant().plus(Duration.ofMinutes(30));
                throw ex;
            }
        }
        return session;
    }

    // Runs an API call with the current token. If Angel One says the token is no longer valid,
    // logs in again and retries exactly once. A second rejection is passed on to the caller.
    public <T> T withToken(Function<String, T> call) {
        String token = getSession().jwtToken();
        try {
            return call.apply(token);
        } catch (SmartApiException e) {
            if (!isSessionProblem(e)) {
                throw e;
            }
            invalidate(token);
            return call.apply(getSession().jwtToken());
        }
    }

    static boolean isSessionProblem(SmartApiException e) {
        return e.getHttpStatus() == 401
                || (e.getErrorCode() != null && SESSION_ERROR_CODES.contains(e.getErrorCode()));
    }

    // Only drops the session if it is still the one that failed. If another thread already
    // logged in again, its fresh session is kept.
    private synchronized void invalidate(String failedToken) {
        if (session != null && session.jwtToken().equals(failedToken)) {
            session = null;
        }
    }

    private boolean isTooOld(SmartApiSession s) {
        return Duration.between(s.loggedInAt(), clock.instant()).compareTo(MAX_AGE) >= 0;
    }
}