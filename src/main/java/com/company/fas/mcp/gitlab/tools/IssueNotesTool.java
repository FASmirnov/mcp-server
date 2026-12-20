package com.company.fas.mcp.gitlab.tools;

import com.company.fas.mcp.common.model.PageResult;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.gitlab.GitlabClient;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolArguments;
import com.company.fas.mcp.mcp.ToolSchema;

import java.util.Map;

/**
 * MCP tool {@code issue_notes}: comments/discussions on a GitLab issue.
 */
public final class IssueNotesTool implements McpTool {

    private final GitlabClient client;
    private final Limits limits;

    public IssueNotesTool(GitlabClient client, Limits limits) {
        this.client = client;
        this.limits = limits;
    }

    @Override
    public String name() {
        return "issue_notes";
    }

    @Override
    public String description() {
        return "List notes (comments) on a GitLab issue, oldest first. System notes are included; check the 'system' flag to filter them out.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchema.object()
                .property("project", ToolSchema.string("Project id (number) or path 'group/sub/project'"))
                .property("iid", ToolSchema.integer("Issue iid"))
                .property("page", ToolSchema.integer("Page number, default 1"))
                .property("max_results", ToolSchema.integer("Items per page (1.." + limits.maxPageSize()
                        + "), default " + limits.defaultPageSize()))
                .required("project", "iid")
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        String project = args.requireString("project");
        long iid = GitlabToolArgs.iid(args);
        int page = GitlabToolArgs.page(args);
        int perPage = GitlabToolArgs.perPage(args, limits);

        PageResult<Map<String, Object>> result = client.issueNotes(project, iid, page, perPage);
        return GitlabToolArgs.pageResult("notes", result, page);
    }
}
