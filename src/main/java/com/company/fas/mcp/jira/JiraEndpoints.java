package com.company.fas.mcp.jira;

import com.company.fas.mcp.common.http.ReadOnlyHttpClient;

import java.util.Locale;

/**
 * Central place for Jira REST endpoints (Data Center and Cloud share {@code /rest/api/{v}}).
 *
 * <p>Cloud difference: on API v3 the issue search lives at {@code /search/jql}
 * (the legacy {@code /search} is deprecated there); Data Center keeps {@code /search}.
 */
public final class JiraEndpoints {

    private final String apiPrefix;
    private final String version;
    private final boolean cloud;

    public JiraEndpoints(String apiVersion) {
        this(apiVersion, false);
    }

    public JiraEndpoints(String apiVersion, boolean cloud) {
        this.version = normalize(apiVersion);
        this.apiPrefix = "/rest/api/" + version;
        this.cloud = cloud;
    }

    public String apiPrefix() {
        return apiPrefix;
    }

    /**
     * {@code GET /rest/api/{version}/search} (DC, Cloud v2) or
     * {@code GET /rest/api/3/search/jql} (Cloud v3).
     */
    public String search() {
        return apiPrefix + (cloud && "3".equals(version) ? "/search/jql" : "/search");
    }

    /**
     * {@code GET /rest/api/{version}/issue/{key}}
     */
    public String issue(String issueKey) {
        return apiPrefix + "/issue/" + ReadOnlyHttpClient.encodePathSegment(issueKey);
    }

    /**
     * {@code GET /rest/api/{version}/issue/{key}/comment}
     */
    public String issueComments(String issueKey) {
        return issue(issueKey) + "/comment";
    }

    /**
     * {@code GET /rest/api/{version}/project}
     */
    public String projects() {
        return apiPrefix + "/project";
    }

    /**
     * {@code GET /rest/api/{version}/field}
     */
    public String fields() {
        return apiPrefix + "/field";
    }

    /**
     * {@code GET /rest/api/{version}/serverInfo}
     */
    public String serverInfo() {
        return apiPrefix + "/serverInfo";
    }

    static String normalize(String apiVersion) {
        if (apiVersion == null || apiVersion.isBlank() || "auto".equalsIgnoreCase(apiVersion.trim())) {
            return "2";
        }
        String normalized = apiVersion.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "2", "v2" -> "2";
            case "3", "v3" -> "3";
            default -> "2";
        };
    }
}
