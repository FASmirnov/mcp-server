package com.company.fas.mcp.common.http;

/**
 * HTTP proxy configuration.
 */
public record ProxySettings(boolean enabled, String host, int port, String username, String password) {

    public static ProxySettings disabled() {
        return new ProxySettings(false, "", 0, "", "");
    }

    public boolean hasCredentials() {
        return username != null && !username.isBlank();
    }
}
