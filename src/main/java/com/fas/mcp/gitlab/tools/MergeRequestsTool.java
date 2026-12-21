package com.company.fas.mcp.gitlab.tools;

import com.company.fas.mcp.common.model.PageResult;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.gitlab.GitlabClient;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolArguments;
import com.company.fas.mcp.mcp.ToolSchema;

import java.util.Map;

/**
 * MCP tool {@code merge_requests}: lists merge requests of a GitLab project.
 */
public final class MergeRequestsTool implements McpTool {

    private final GitlabClient client;
    private final Limits limits;

    public MergeRequestsTool(GitlabClient client, Limits limits) {
        this.client = client;
        this.limits = limits;
    }

    @Override
    public String name() {
        return "merge_requests";
    }

    @Override
    public String description() {
        return "List merge requests in a GitLab project. Filter by state: opened (default), closed, merged, all, locked. Returns titles, branches, assignees and web urls. Use 'merge_request' for full details of one MR.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return GitlabToolArgs.projectSchema(limits)
                .property("state", ToolSchema.string("MR state: opened, closed, merged, locked or all (default opened)"))
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        String project = args.requireString("project");
        String state = args.optionalString("state");
        int page = GitlabToolArgs.page(args);
        int perPage = GitlabToolArgs.perPage(args, limits);

        PageResult<Map<String, Object>> result = client.mergeRequests(project, state, page, perPage);
        return GitlabToolArgs.pageResult("merge_requests", result, page);
    }
}
