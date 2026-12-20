package com.company.fas.mcp.common.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Objects;

/**
 * Wrapper for a secret value (PAT). {@link #toString()} and {@link #hashCode()} never reveal the value,
 * so accidental logging of configuration objects cannot leak credentials.
 */
public final class SecretString {

    private static final String MASK = "****";

    private final String value;

    private SecretString(String value) {
        this.value = value;
    }

    public static SecretString of(String value) {
        return new SecretString(value);
    }

    public static SecretString empty() {
        return new SecretString("");
    }

    /**
     * Returns the raw secret value. Call only where the credential is actually required
     * (HTTP Authorization header) and never log the result.
     */
    public String reveal() {
        return value == null ? "" : value;
    }

    public boolean isBlank() {
        return value == null || value.isBlank();
    }

    public int length() {
        return value == null ? 0 : value.length();
    }

    @Override
    public String toString() {
        return MASK;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof SecretString that)) {
            return false;
        }
        return MessageDigest.isEqual(
                reveal().getBytes(StandardCharsets.UTF_8),
                that.reveal().getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public int hashCode() {
        return Objects.hash(MASK);
    }
}
