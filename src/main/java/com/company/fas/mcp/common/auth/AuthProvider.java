package com.company.fas.mcp.common.auth;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/**
 * Supplies the authentication headers for outgoing product requests.
 */
@FunctionalInterface
public interface AuthProvider {

    /**
     * @return full {@code Authorization} header value, e.g. {@code Bearer <token>}
     */
    String authorizationHeader();

    /**
     * @return all authentication headers to send with each request
     */
    default Map<String, String> headers() {
        return Map.of("Authorization", authorizationHeader());
    }

    /**
     * PAT based authentication for Jira Data Center and Confluence Data Center
     * ({@code Authorization: Bearer <PAT>}).
     */
    static AuthProvider bearer(SecretString token) {
        return () -> "Bearer " + token.reveal();
    }

    /**
     * HTTP Basic authentication for products where PAT is not available.
     */
    static AuthProvider basic(String username, SecretString password) {
        return () -> "Basic " + Base64.getEncoder().encodeToString(
                (username + ":" + password.reveal()).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Token authentication via a custom header, e.g. GitLab {@code PRIVATE-TOKEN}.
     */
    static AuthProvider tokenHeader(String name, SecretString token) {
        return new AuthProvider() {
            @Override
            public String authorizationHeader() {
                return "";
            }

            @Override
            public Map<String, String> headers() {
                return Map.of(name, token.reveal());
            }
        };
    }
}
