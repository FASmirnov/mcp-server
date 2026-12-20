package com.company.fas.mcp.jira;

import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.exception.ErrorCode;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;

/**
 * Resolves the Jira REST API version.
 *
 * <p>With {@code api-version: auto} the resolver probes {@code /rest/api/{v}/serverInfo}
 * for the supported versions and caches the first one that answers successfully.
 * Authentication and network failures are propagated instead of being hidden by a fallback.
 */
public final class JiraApiVersionResolver {

    private static final Logger log = LoggerFactory.getLogger(JiraApiVersionResolver.class);
    private static final List<String> CANDIDATES = List.of("v2", "v3");
    /** Cloud prefers v3: it is the only version with the non-deprecated {@code /search/jql} endpoint. */
    private static final List<String> CLOUD_CANDIDATES = List.of("v3", "v2");

    private final ReadOnlyHttpClient httpClient;
    private final String configuredVersion;
    private final List<String> candidates;
    private volatile String resolved;

    public JiraApiVersionResolver(ReadOnlyHttpClient httpClient, String configuredVersion) {
        this(httpClient, configuredVersion, false);
    }

    public JiraApiVersionResolver(ReadOnlyHttpClient httpClient, String configuredVersion, boolean cloud) {
        this.httpClient = httpClient;
        this.configuredVersion = configuredVersion == null ? "auto" : configuredVersion;
        this.candidates = cloud ? CLOUD_CANDIDATES : CANDIDATES;
    }

    /**
     * Resolved version in the canonical {@code v2} / {@code v3} form.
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
                resolved = "v" + JiraEndpoints.normalize(configuredVersion);
                return resolved;
            }
            for (String candidate : candidates) {
                try {
                    httpClient.get(new JiraEndpoints(candidate).serverInfo(), Map.of());
                    resolved = candidate;
                    log.info("Jira REST API version auto-detected: {}", resolved);
                    return resolved;
                } catch (FasMcpException e) {
                    ErrorCode code = e.errorCode();
                    if (code == ErrorCode.JIRA_RESOURCE_NOT_FOUND || code == ErrorCode.JIRA_BAD_REQUEST) {
                        log.debug("Jira REST API {} is not available: {}", candidate, e.toAgentMessage());
                        continue;
                    }
                    throw e;
                }
            }
            resolved = "v2";
            log.warn("Jira REST API auto-detection failed, falling back to {}", resolved);
            return resolved;
        }
    }
}
