package com.equilytics.smartapi.auth;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class TotpGeneratorTest {

    // Test values from RFC 6238, the TOTP standard. The secret is the ASCII text
    // "12345678901234567890" written in Base32. The RFC lists 8-digit codes and we use 6,
    // which are the last six digits of those (94287082 becomes 287082).
    private static final String SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

    private final TotpGenerator generator = new TotpGenerator(Clock.systemUTC());

    private String codeAt(long epochSecond) {
        return generator.generate(SECRET, Instant.ofEpochSecond(epochSecond));
    }

    @Test
    void generate_matchesRfc6238TestValues() {
        assertEquals("287082", codeAt(59L));
        assertEquals("081804", codeAt(1111111109L));
        assertEquals("050471", codeAt(1111111111L));
        assertEquals("005924", codeAt(1234567890L));
        assertEquals("279037", codeAt(2000000000L));
        assertEquals("353130", codeAt(20000000000L));
    }

    @Test
    void generate_keepsLeadingZeros() {
        String code = codeAt(1234567890L);

        assertEquals(6, code.length());
        assertTrue(code.startsWith("00"));
    }

    @Test
    void generate_codeChangesEvery30Seconds() {
        assertNotEquals(codeAt(29L), codeAt(30L));   // 29 and 30 are in different steps
        assertEquals(codeAt(30L), codeAt(59L));      // 30 and 59 are in the same step
    }

    @Test
    void generate_withoutATime_usesTheClock() {
        Clock fixed = Clock.fixed(Instant.ofEpochSecond(59L), ZoneOffset.UTC);

        assertEquals("287082", new TotpGenerator(fixed).generate(SECRET));
    }

    @Test
    void generate_ignoresCaseSpacesAndHyphensInTheSecret() {
        String messy = "gezd gnbv-gy3t qojq gezd gnbv gy3t qojq";

        assertEquals("287082", generator.generate(messy, Instant.ofEpochSecond(59L)));
    }

    @Test
    void generate_secretThatIsNotBase32_throws() {
        assertThrows(IllegalArgumentException.class, () ->
                generator.generate("not base32!!", Instant.ofEpochSecond(59L)));
    }

    @Test
    void generate_blankSecret_throws() {
        assertThrows(IllegalArgumentException.class, () ->
                generator.generate("   ", Instant.ofEpochSecond(59L)));
    }
}