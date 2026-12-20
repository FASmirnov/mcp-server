package com.company.fas.mcp.common.util;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Masks secrets (personal access tokens) before they reach logs or error messages.
 *
 * <p>Two independent layers are used:
 * <ol>
 *   <li>exact replacement of every secret registered at runtime;</li>
 *   <li>pattern based masking of {@code Authorization: Bearer ...} values.</li>
 * </ol>
 */
public final class SecretMasker {

    public static final String MASK = "****";

    private static final Pattern BEARER_PATTERN =
            Pattern.compile("(?i)(Bearer\\s+)[A-Za-z0-9._~+/=\\-]+");
    private static final Set<String> SECRETS = ConcurrentHashMap.newKeySet();

    private SecretMasker() {
    }

    /**
     * Registers a secret value to be masked in all subsequent log messages and errors.
     * Very short values are ignored to avoid corrupting unrelated text.
     */
    public static void register(String secret) {
        if (secret != null && secret.length() >= 4) {
            SECRETS.add(secret);
        }
    }

    public static void clear() {
        SECRETS.clear();
    }

    public static String mask(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String result = text;
        for (String secret : SECRETS) {
            if (result.contains(secret)) {
                result = result.replace(secret, MASK);
            }
        }
        return BEARER_PATTERN.matcher(result).replaceAll("$1" + MASK);
    }

    /**
     * Returns a masked representation of an Authorization header value.
     */
    public static String maskAuthorizationHeader(String headerValue) {
        if (headerValue == null) {
            return null;
        }
        return "Bearer " + MASK;
    }
}
