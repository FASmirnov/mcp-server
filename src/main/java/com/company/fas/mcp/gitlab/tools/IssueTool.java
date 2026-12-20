package com.company.fas.mcp.gitlab.tools;

import com.company.fas.mcp.gitlab.GitlabClient;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolArguments;
import com.company.fas.mcp.mcp.ToolSchema;

import java.util.Map;

/**
 * MCP tool {@code issue}: full details of one GitLab issue.
 */
public final class IssueTool implements McpTool {

    private final GitlabClient client;

    public IssueTool(GitlabClient client) {
        this.client = client;
    }

    @Override
    public String name() {
        return "issue";
    }

    @Override
    public String description() {
        return "Get full details of one GitLab issue by iid: title, description, labels, state, assignees, milestone, time tracking and web url. The iid comes from the issues tool.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchema.object()
                .property("project", ToolSchema.string("Project id (number) or path 'group/sub/project'"))
                .property("iid", ToolSchema.integer("Issue iid (the number shown in the issue URL, e.g. 42)"))
                .required("project", "iid")
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        String project = args.requireString("project");
        long iid = GitlabToolArgs.iid(args);
        return client.issue(project, iid);
    }
}
