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
 * MCP tool {@code projects}: lists Bitbucket projects.
 */
public final class ProjectsTool implements McpTool {

    private final BitbucketApi client;
    private final Limits limits;

    public ProjectsTool(BitbucketApi client, Limits limits) {
        this.client = client;
        this.limits = limits;
    }

    @Override
    public String name() {
        return "projects";
    }

    @Override
    public String description() {
        return "List Bitbucket projects (keys and names). Use this first to discover project keys needed by the repositories and pull_requests tools.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchema.object()
                .property("max_results", ToolSchema.integer("Page size (1.." + limits.maxPageSize()
                        + "), default " + limits.defaultPageSize()))
                .property("start", ToolSchema.integer("Offset of the first result, default 0"))
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        int maxResults = args.optionalInt("max_results", limits.defaultPageSize(), 1, limits.maxPageSize());
        int start = args.optionalInt("start", 0, 0, Integer.MAX_VALUE);

        PageResult<Map<String, Object>> page = client.projects(start, maxResults);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("start", page.startAt());
        result.put("max_results", page.maxResults());
        result.put("total", page.total());
        result.put("has_more", page.hasMore());
        result.put("returned", page.items().size());
        result.put("projects", page.items());
        return result;
    }
}
