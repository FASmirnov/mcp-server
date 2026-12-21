package com.company.fas.mcp.bitbucket;

import com.company.fas.mcp.common.http.ReadOnlyHttpClient;

/**
 * Bitbucket Data Center / Server REST API endpoints ({@code /rest/api/1.0}).
 */
public final class BitbucketEndpoints {

    private static final String API_PREFIX = "/rest/api/1.0";

    public String projects() {
        return API_PREFIX + "/projects";
    }

    public String projectRepos(String projectKey) {
        return API_PREFIX + "/projects/" + ReadOnlyHttpClient.encodePathSegment(projectKey) + "/repos";
    }

    public String pullRequests(String projectKey, String repoSlug) {
        return projectRepos(projectKey) + "/" + ReadOnlyHttpClient.encodePathSegment(repoSlug) + "/pull-requests";
    }

    public String pullRequest(String projectKey, String repoSlug, long id) {
        return pullRequests(projectKey, repoSlug) + "/" + id;
    }

    public String pullRequestActivities(String projectKey, String repoSlug, long id) {
        return pullRequest(projectKey, repoSlug, id) + "/activities";
    }

    public String commits(String projectKey, String repoSlug) {
        return projectRepos(projectKey) + "/" + ReadOnlyHttpClient.encodePathSegment(repoSlug) + "/commits";
    }
}
