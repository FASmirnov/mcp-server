package com.fas.mcp.gitlab.tools;

import com.fas.mcp.common.model.PageResult;
import com.fas.mcp.config.Limits;
import com.fas.mcp.gitlab.GitlabClient;
import com.fas.mcp.mcp.McpTool;
import com.fas.mcp.mcp.ToolArguments;
import com.fas.mcp.mcp.ToolSchema;

import java.util.Map;

/**
 * MCP tool {@code issues}: lists issues of a GitLab project.
 */
public final class IssuesTool implements McpTool {

    private final GitlabClient client;
    private final Limits limits;

    public IssuesTool(GitlabClient client, Limits limits) {
        this.client = client;
        this.limits = limits;
    }

    @Override
    public String name() {
        return "issues";
    }

    @Override
    public String description() {
        return "List issues in a GitLab project. Filter by state: opened (default), closed, all. Returns titles, labels, assignees, state and web urls. Use 'issue' for full details of one issue.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return GitlabToolArgs.projectSchema(limits)
                .property("state", ToolSchema.string("Issue state: opened, closed or all (default opened)"))
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        String project = args.requireString("project");
        String state = args.optionalString("state");
        int page = GitlabToolArgs.page(args);
        int perPage = GitlabToolArgs.perPage(args, limits);

        PageResult<Map<String, Object>> result = client.issues(project, state, page, perPage);
        return GitlabToolArgs.pageResult("issues", result, page);
    }
}
