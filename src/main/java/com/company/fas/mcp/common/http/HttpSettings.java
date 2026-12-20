package com.company.fas.mcp.common.http;

import java.time.Duration;

/**
 * Common HTTP client settings shared by Jira and Confluence modules.
 *
 * @param connectTimeout    TCP/TLS connect timeout
 * @param requestTimeout    timeout of a single HTTP request
 * @param maxResponseBytes  hard limit of a response body kept in memory
 * @param maxRetries        number of retries for transient errors (429 / 502 / 503)
 * @param maxRetryWait      upper bound of a single retry delay; longer Retry-After values are not awaited
 * @param proxy             HTTP proxy settings
 * @param ssl               TLS trust settings
 */
public record HttpSettings(
        Duration connectTimeout,
        Duration requestTimeout,
        int maxResponseBytes,
        int maxRetries,
        Duration maxRetryWait,
        ProxySettings proxy,
        SslSettings ssl) {

    public HttpSettings withRequestTimeout(Duration timeout) {
        return new HttpSettings(connectTimeout, timeout, maxResponseBytes, maxRetries, maxRetryWait, proxy, ssl);
    }
}
