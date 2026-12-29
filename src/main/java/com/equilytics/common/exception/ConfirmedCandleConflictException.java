package com.equilytics.common.exception;

import java.sql.SQLException;

/** A provider write conflicts with operator-confirmed daily evidence. Never retry blindly. */
public final class ConfirmedCandleConflictException extends RuntimeException {
    public ConfirmedCandleConflictException(Throwable cause) {
        super("Confirmed daily candle requires explicit reconciliation", cause);
    }

    public static boolean isDatabaseConflict(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql) {
                for (SQLException next = sql; next != null; next = next.getNextException()) {
                    if ("EQ001".equals(next.getSQLState())) return true;
                }
            }
        }
        return false;
    }
}
