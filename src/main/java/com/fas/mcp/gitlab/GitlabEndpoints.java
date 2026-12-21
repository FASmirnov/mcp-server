package com.company.fas.mcp.gitlab;

import com.company.fas.mcp.common.http.ReadOnlyHttpClient;

/**
 * GitLab REST API v4 endpoints. Works for gitlab.com and self-hosted instances —
 * only the base URL differs.
 */
public final class GitlabEndpoints {

    private static final String API_PREFIX = "/api/v4";

    public String projects() {
        return API_PREFIX + "/projects";
    }

    public String project(String projectId) {
        return API_PREFIX + "/projects/" + encodeProject(projectId);
    }

    public String issues(String projectId) {
        return project(projectId) + "/issues";
    }

    public String issue(String projectId, long iid) {
        return issues(projectId) + "/" + iid;
    }

    public String issueNotes(String projectId, long iid) {
        return issue(projectId, iid) + "/notes";
    }

    public String mergeRequests(String projectId) {
        return project(projectId) + "/merge_requests";
    }

    public String mergeRequest(String projectId, long iid) {
        return mergeRequests(projectId) + "/" + iid;
    }

    /**
     * GitLab accepts either a numeric project id or a URL-encoded {@code group/sub/project}
     * path. {@link ReadOnlyHttpClient#encodePathSegment} already turns {@code /} into {@code %2F}.
     */
    private static String encodeProject(String projectId) {
        return ReadOnlyHttpClient.encodePathSegment(projectId);
    }
}
