package com.company.fas.mcp.gitlab.tools;

import com.company.fas.mcp.common.model.PageResult;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.gitlab.GitlabClient;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolArguments;
import com.company.fas.mcp.mcp.ToolSchema;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MCP tool {@code projects}: lists GitLab projects visible to the token owner.
 */
public final class ProjectsTool implements McpTool {

    private final GitlabClient client;
    private final Limits limits;

    public ProjectsTool(GitlabClient client, Limits limits) {
        this.client = client;
        this.limits = limits;
    }

    @Override
    public String name() {
        return "projects";
    }

    @Override
    public String description() {
        return "List GitLab projects the token can access (membership), most recently active first. Returns project ids and paths_with_namespace needed by the issues and merge_requests tools.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return GitlabToolArgs.pageSchema(limits)
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        int page = args.optionalInt("page", 1, 1, Integer.MAX_VALUE);
        int perPage = args.optionalInt("max_results", limits.defaultPageSize(), 1, limits.maxPageSize());

        PageResult<Map<String, Object>> result = client.projects(page, perPage);
        return GitlabToolArgs.pageResult("projects", result, page);
    }
}
