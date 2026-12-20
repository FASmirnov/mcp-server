package com.company.fas.mcp.bitbucket.tools;

import com.company.fas.mcp.bitbucket.BitbucketApi;
import com.company.fas.mcp.common.model.PageResult;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolArguments;
import com.company.fas.mcp.mcp.ToolSchema;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MCP tool {@code pull_request_comments}: comments on a Bitbucket pull request.
 */
public final class PullRequestCommentsTool implements McpTool {

    private final BitbucketApi client;
    private final Limits limits;

    public PullRequestCommentsTool(BitbucketApi client, Limits limits) {
        this.client = client;
        this.limits = limits;
    }

    @Override
    public String name() {
        return "pull_request_comments";
    }

    @Override
    public String description() {
        return "List comments on a Bitbucket pull request. Pages come from the activity feed, so a page may contain fewer comments than max_results.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchema.object()
                .property("project_key", ToolSchema.string("Bitbucket project key"))
                .property("repo_slug", ToolSchema.string("Repository slug"))
                .property("id", ToolSchema.integer("Pull request id"))
                .property("max_results", ToolSchema.integer("Page size (1.." + limits.maxPageSize()
                        + "), default " + limits.defaultPageSize()))
                .property("start", ToolSchema.integer("Offset of the first result, default 0"))
                .required("project_key", "repo_slug", "id")
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        String projectKey = args.requireString("project_key");
        String repoSlug = args.requireString("repo_slug");
        int id = requiredId(args);
        int maxResults = args.optionalInt("max_results", limits.defaultPageSize(), 1, limits.maxPageSize());
        int start = args.optionalInt("start", 0, 0, Integer.MAX_VALUE);

        PageResult<Map<String, Object>> page = client.pullRequestComments(projectKey, repoSlug, id, start, maxResults);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("project_key", projectKey);
        result.put("repo_slug", repoSlug);
        result.put("pull_request_id", id);
        result.put("start", page.startAt());
        result.put("max_results", page.maxResults());
        result.put("total", page.total());
        result.put("has_more", page.hasMore());
        result.put("returned", page.items().size());
        result.put("comments", page.items());
        return result;
    }

    private static int requiredId(ToolArguments args) {
        int id = args.optionalInt("id", -1, 1, Integer.MAX_VALUE);
        if (id < 0) {
            throw new com.company.fas.mcp.common.exception.FasMcpException(
                    com.company.fas.mcp.common.exception.ErrorCode.INVALID_ARGUMENTS,
                    "Параметр 'id' обязателен.");
        }
        return id;
    }
}
