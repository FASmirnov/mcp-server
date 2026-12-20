package com.company.fas.mcp.bitbucket.cloud;

import com.company.fas.mcp.common.http.ReadOnlyHttpClient;

/**
 * Bitbucket Cloud REST API endpoints ({@code /2.0}, always on {@code api.bitbucket.org}
 * or a custom domain for Data Center–hosted "cloud" is not applicable — this class is
 * only used when {@code deployment=cloud}).
 */
public final class BitbucketCloudEndpoints {

    private static final String API_PREFIX = "/2.0";

    public String workspaces() {
        return API_PREFIX + "/workspaces";
    }

    public String repositories(String workspace) {
        return API_PREFIX + "/repositories/" + ReadOnlyHttpClient.encodePathSegment(workspace);
    }

    public String pullRequests(String workspace, String repoSlug) {
        return repository(workspace, repoSlug) + "/pullrequests";
    }

    public String pullRequest(String workspace, String repoSlug, long id) {
        return pullRequests(workspace, repoSlug) + "/" + id;
    }

    public String pullRequestComments(String workspace, String repoSlug, long id) {
        return pullRequest(workspace, repoSlug, id) + "/comments";
    }

    public String commits(String workspace, String repoSlug) {
        return repository(workspace, repoSlug) + "/commits";
    }

    public String user() {
        return API_PREFIX + "/user";
    }

    private static String repository(String workspace, String repoSlug) {
        return API_PREFIX + "/repositories/" + ReadOnlyHttpClient.encodePathSegment(workspace)
                + "/" + ReadOnlyHttpClient.encodePathSegment(repoSlug);
    }
}
