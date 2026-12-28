package com.equilytics.common.security;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class LocalApiGuardTest {
    @Test void localCliAndViteAllowed() {
        assertTrue(LocalApiGuard.allowed("localhost:8080",null,null));
        assertTrue(LocalApiGuard.allowed("127.0.0.1:8080","http://127.0.0.1:5173","same-origin"));
    }
    @Test void rebindingAndForeignOriginDenied() {
        assertFalse(LocalApiGuard.allowed("attacker.example:8080",null,null));
        assertFalse(LocalApiGuard.allowed("localhost:8080","https://attacker.example","cross-site"));
        assertFalse(LocalApiGuard.allowed("localhost:8080",null,"cross-site"));
        assertFalse(LocalApiGuard.allowed("localhost:8080","null",null));
    }
}
