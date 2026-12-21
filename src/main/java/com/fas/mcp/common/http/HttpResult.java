package com.company.fas.mcp.common.http;

import java.net.http.HttpHeaders;
import java.nio.charset.StandardCharsets;

/**
 * Result of a successful (HTTP 2xx) read-only request.
 */
public record HttpResult(int status, HttpHeaders headers, byte[] body) {

    public String bodyAsString() {
        return new String(body, StandardCharsets.UTF_8);
    }

    public String header(String name) {
        return headers.firstValue(name).orElse(null);
    }
}
