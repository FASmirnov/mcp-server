package com.company.fas.mcp.jira;

import com.company.fas.mcp.common.auth.SecretString;

import java.net.URI;
import java.time.Duration;

/**
 * Resolved Jira Data Center connection settings.
 *
 * @param baseUrl    base URL of the Jira instance, e.g. {@code https://jira.company.local}
 * @param apiVersion {@code auto}, {@code v2} or {@code v3}
 * @param pat        personal access token
 * @param timeout    per-request timeout
 */
public record JiraConfig(URI baseUrl, String apiVersion, SecretString pat, Duration timeout) {

    @Override
    public String toString() {
        return "JiraConfig[baseUrl=" + baseUrl + ", apiVersion=" + apiVersion + ", pat=****, timeout=" + timeout + "]";
    }
}
