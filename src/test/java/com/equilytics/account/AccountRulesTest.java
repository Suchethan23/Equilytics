package com.equilytics.account;
import org.junit.jupiter.api.Test;
import java.time.Duration;
import static org.junit.jupiter.api.Assertions.*;
class AccountRulesTest {
    @Test void canonicalEmailAndInvalidNames() {
        assertEquals("alice@example.test",AccountRules.email(" Alice@EXAMPLE.TEST "));
        assertThrows(IllegalArgumentException.class,()->AccountRules.email("not-an-email"));
        assertThrows(IllegalArgumentException.class,()->AccountRules.label("a\nb"));
    }
    @Test void passwordBoundsUseUtf8Bytes() {
        assertDoesNotThrow(()->AccountRules.password("a".repeat(72)));
        assertThrows(IllegalArgumentException.class,()->AccountRules.password("a".repeat(73)));
        assertThrows(IllegalArgumentException.class,()->AccountRules.password("é".repeat(37)));
        assertThrows(IllegalArgumentException.class,()->AccountRules.password("short"));
        assertFalse(AccountRules.loginPasswordAllowed("abc\0def"));
    }
    @Test void recoveryRequiresExactPasswordConfirmation() {
        char[] first="synthetic-recovery-123".toCharArray();
        assertEquals("synthetic-recovery-123",AdminPasswordRecovery.confirmedPassword(first,first.clone()));
        assertThrows(IllegalArgumentException.class,()->AdminPasswordRecovery.confirmedPassword(first,"Synthetic-recovery-123".toCharArray()));
        assertThrows(IllegalArgumentException.class,()->AdminPasswordRecovery.confirmedPassword(first,null));
        assertThrows(IllegalArgumentException.class,()->AdminPasswordRecovery.confirmedPassword("short".toCharArray(),"short".toCharArray()));
    }
    @Test void attemptsBoundedAndReset() {
        var budget=new AttemptBudget();long now=System.nanoTime();
        for(int i=0;i<10;i++)assertTrue(budget.take("same",now));
        assertFalse(budget.take("same",now));
        for(int i=0;i<50;i++)assertTrue(budget.take("other"+i,now));
        assertFalse(budget.take("new",now));
        assertTrue(budget.take("same",now+Duration.ofMinutes(6).toNanos()));
    }
}
