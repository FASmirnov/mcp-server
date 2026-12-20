package com.company.fas.mcp.confluence;

import com.company.fas.mcp.common.http.ReadOnlyHttpClient;

/**
 * Central place for Confluence Data Center REST endpoints.
 *
 * <p>Confluence Data Center serves a single REST API (v1) at the unversioned
 * {@code /rest/api} path — there is no {@code /rest/api/} segment. The
 * {@code apiVersion} argument is kept for forward compatibility (e.g. a future
 * Cloud v2 API under a different base path) and currently always resolves to v1.
 */
public final class ConfluenceEndpoints {

    private final String apiPrefix;

    public ConfluenceEndpoints(String apiVersion) {
        this.apiPrefix = "/rest/api";
    }

    public String apiPrefix() {
        return apiPrefix;
    }

    /**
     * {@code GET /rest/api/content/search}
     */
    public String contentSearch() {
        return apiPrefix + "/content/search";
    }

    /**
     * {@code GET /rest/api/content/{id}}
     */
    public String content(String pageId) {
        return apiPrefix + "/content/" + ReadOnlyHttpClient.encodePathSegment(pageId);
    }

    /**
     * {@code GET /rest/api/content/{id}/child/page}
     */
    public String childPages(String pageId) {
        return content(pageId) + "/child/page";
    }

    /**
     * {@code GET /rest/api/content/{id}/child/comment}
     */
    public String childComments(String pageId) {
        return content(pageId) + "/child/comment";
    }

    /**
     * {@code GET /rest/api/space}
     */
    public String spaces() {
        return apiPrefix + "/space";
    }

    /**
     * Canonical API version label. Confluence Data Center has exactly one REST API version.
     */
    static String normalize(String apiVersion) {
        return "v1";
    }
}
