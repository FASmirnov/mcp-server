package com.company.fas.mcp.confluence;

import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;

/**
 * Resolves the Confluence REST API version.
 *
 * <p>Confluence Data Center exposes a single unversioned v1 API at {@code /rest/api}, so
 * {@code auto} simply probes a lightweight endpoint ({@code /rest/api/space?limit=1}) to
 * verify that the base URL really serves Confluence before the runtime is created.
 * Authentication and network failures are propagated instead of being hidden by a fallback.
 */
public final class ConfluenceApiVersionResolver {

    private static final Logger log = LoggerFactory.getLogger(ConfluenceApiVersionResolver.class);
    private static final List<String> CANDIDATES = List.of("v1");

    private final ReadOnlyHttpClient httpClient;
    private final String configuredVersion;
    private volatile String resolved;

    public ConfluenceApiVersionResolver(ReadOnlyHttpClient httpClient, String configuredVersion) {
        this.httpClient = httpClient;
        this.configuredVersion = configuredVersion == null ? "auto" : configuredVersion;
    }

    /**
     * Resolved version in the canonical {@code v1} form.
     */
    public String resolve() {
        String current = resolved;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (resolved != null) {
                return resolved;
            }
            if (!"auto".equalsIgnoreCase(configuredVersion)) {
                resolved = ConfluenceEndpoints.normalize(configuredVersion);
                return resolved;
            }
            for (String candidate : CANDIDATES) {
                try {
                    httpClient.get(new ConfluenceEndpoints(candidate).spaces(), Map.of("limit", "1"));
                    resolved = candidate;
                    log.info("Confluence REST API version auto-detected: {}", resolved);
                    return resolved;
                } catch (FasMcpException e) {
                    log.debug("Confluence REST API {} probe failed: {}", candidate, e.toAgentMessage());
                    throw e;
                }
            }
            resolved = "v1";
            return resolved;
        }
    }
}
