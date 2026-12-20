package com.company.fas.mcp.bitbucket;

import com.company.fas.mcp.common.model.PageResult;

import java.util.Map;

/**
 * Read-only operations shared by Bitbucket Data Center ({@code /rest/api/1.0})
 * and Bitbucket Cloud ({@code /2.0}) clients.
 */
public interface BitbucketApi {

    /** Projects on Data Center, workspaces on Cloud. */
    PageResult<Map<String, Object>> projects(int start, int limit);

    PageResult<Map<String, Object>> repositories(String projectKey, int start, int limit);

    PageResult<Map<String, Object>> pullRequests(String projectKey, String repoSlug,
                                                 String state, int start, int limit);

    Map<String, Object> pullRequest(String projectKey, String repoSlug, long id);

    PageResult<Map<String, Object>> pullRequestComments(String projectKey, String repoSlug,
                                                        long id, int start, int limit);

    PageResult<Map<String, Object>> commits(String projectKey, String repoSlug, int start, int limit);
}
