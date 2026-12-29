package com.equilytics.common.exception;

import org.junit.jupiter.api.Test;
import java.sql.SQLException;
import java.sql.BatchUpdateException;
import static org.junit.jupiter.api.Assertions.*;

class ConfirmedCandleConflictExceptionTest {
    @Test void detectsNestedBatchSqlState() {
        var batch=new BatchUpdateException();
        batch.setNextException(new SQLException("fixture", "EQ001"));
        assertTrue(ConfirmedCandleConflictException.isDatabaseConflict(new RuntimeException(batch)));
    }
    @Test void doesNotMisclassifyOtherDatabaseErrors() {
        assertFalse(ConfirmedCandleConflictException.isDatabaseConflict(new SQLException("fixture", "23505")));
        assertFalse(ConfirmedCandleConflictException.isDatabaseConflict(new IllegalStateException()));
    }
}
