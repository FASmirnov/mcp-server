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
 * MCP tool {@code commits}: lists commits of a Bitbucket repository.
 */
public final class CommitsTool implements McpTool {

    private final BitbucketApi client;
    private final Limits limits;

    public CommitsTool(BitbucketApi client, Limits limits) {
        this.client = client;
        this.limits = limits;
    }

    @Override
    public String name() {
        return "commits";
    }

    @Override
    public String description() {
        return "List commits in a Bitbucket repository, newest first. Returns commit ids, messages, authors and timestamps.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchema.object()
                .property("project_key", ToolSchema.string("Bitbucket project key"))
                .property("repo_slug", ToolSchema.string("Repository slug"))
                .property("max_results", ToolSchema.integer("Page size (1.." + limits.maxPageSize()
                        + "), default " + limits.defaultPageSize()))
                .property("start", ToolSchema.integer("Offset of the first result, default 0"))
                .required("project_key", "repo_slug")
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        String projectKey = args.requireString("project_key");
        String repoSlug = args.requireString("repo_slug");
        int maxResults = args.optionalInt("max_results", limits.defaultPageSize(), 1, limits.maxPageSize());
        int start = args.optionalInt("start", 0, 0, Integer.MAX_VALUE);

        PageResult<Map<String, Object>> page = client.commits(projectKey, repoSlug, start, maxResults);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("project_key", projectKey);
        result.put("repo_slug", repoSlug);
        result.put("start", page.startAt());
        result.put("max_results", page.maxResults());
        result.put("total", page.total());
        result.put("has_more", page.hasMore());
        result.put("returned", page.items().size());
        result.put("commits", page.items());
        return result;
    }
}
