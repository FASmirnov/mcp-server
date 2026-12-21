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
 * MCP tool {@code repositories}: lists repositories of a Bitbucket project.
 */
public final class RepositoriesTool implements McpTool {

    private final BitbucketApi client;
    private final Limits limits;

    public RepositoriesTool(BitbucketApi client, Limits limits) {
        this.client = client;
        this.limits = limits;
    }

    @Override
    public String name() {
        return "repositories";
    }

    @Override
    public String description() {
        return "List repositories in a Bitbucket project. Requires the project key (see the projects tool). Returns repository slugs needed by the pull_requests and commits tools.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchema.object()
                .property("project_key", ToolSchema.string("Bitbucket project key, e.g. 'PROJ'"))
                .property("max_results", ToolSchema.integer("Page size (1.." + limits.maxPageSize()
                        + "), default " + limits.defaultPageSize()))
                .property("start", ToolSchema.integer("Offset of the first result, default 0"))
                .required("project_key")
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        String projectKey = args.requireString("project_key");
        int maxResults = args.optionalInt("max_results", limits.defaultPageSize(), 1, limits.maxPageSize());
        int start = args.optionalInt("start", 0, 0, Integer.MAX_VALUE);

        PageResult<Map<String, Object>> page = client.repositories(projectKey, start, maxResults);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("project_key", projectKey);
        result.put("start", page.startAt());
        result.put("max_results", page.maxResults());
        result.put("total", page.total());
        result.put("has_more", page.hasMore());
        result.put("returned", page.items().size());
        result.put("repositories", page.items());
        return result;
    }
}
