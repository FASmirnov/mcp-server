package com.company.fas.mcp.common;

import com.company.fas.mcp.common.auth.SecretString;
import com.company.fas.mcp.common.util.SecretMasker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecretMaskerTest {

    @AfterEach
    void cleanup() {
        SecretMasker.clear();
    }

    @Test
    void masksRegisteredSecret() {
        SecretMasker.register("super-secret-token");
        String masked = SecretMasker.mask("Authorization: Bearer super-secret-token failed");
        assertFalse(masked.contains("super-secret-token"), masked);
        assertTrue(masked.contains("****"), masked);
    }

    @Test
    void masksBearerHeaderWithoutRegistration() {
        String masked = SecretMasker.mask("header Authorization: Bearer abcdef123456");
        assertFalse(masked.contains("abcdef123456"), masked);
        assertTrue(masked.contains("Bearer ****"), masked);
    }

    @Test
    void ignoresVeryShortSecrets() {
        SecretMasker.register("ab");
        assertEquals("ab", SecretMasker.mask("ab"));
    }

    @Test
    void handlesNullAndEmpty() {
        assertEquals(null, SecretMasker.mask(null));
        assertEquals("", SecretMasker.mask(""));
    }

    @Test
    void masksAuthorizationHeaderValue() {
        assertEquals("Bearer ****", SecretMasker.maskAuthorizationHeader("Bearer abcdef123456"));
    }

    @Test
    void secretStringNeverRevealsValue() {
        SecretString secret = SecretString.of("my-personal-access-token");
        assertEquals("****", secret.toString());
        assertEquals("my-personal-access-token", secret.reveal());
        assertEquals("****", SecretString.of("my-personal-access-token").toString());
        assertTrue(secret.equals(SecretString.of("my-personal-access-token")));
        assertFalse(secret.equals(SecretString.of("other-token")));
        assertEquals(SecretString.of("x").hashCode(), SecretString.of("y").hashCode());
    }
}
