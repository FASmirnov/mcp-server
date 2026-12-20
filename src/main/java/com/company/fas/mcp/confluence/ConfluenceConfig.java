package com.company.fas.mcp.confluence;

import com.company.fas.mcp.common.auth.SecretString;

import java.net.URI;
import java.time.Duration;

/**
 * Resolved Confluence Data Center connection settings.
 *
 * @param baseUrl    base URL of the Confluence instance, e.g. {@code https://confluence.company.local}
 * @param apiVersion REST API version, {@code v1} for Confluence Data Center
 * @param pat        personal access token
 * @param timeout    per-request timeout
 */
public record ConfluenceConfig(URI baseUrl, String apiVersion, SecretString pat, Duration timeout) {

    @Override
    public String toString() {
        return "ConfluenceConfig[baseUrl=" + baseUrl + ", apiVersion=" + apiVersion + ", pat=****, timeout=" + timeout + "]";
    }
}
