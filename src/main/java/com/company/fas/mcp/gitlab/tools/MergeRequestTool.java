package com.company.fas.mcp.gitlab.tools;

import com.company.fas.mcp.gitlab.GitlabClient;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolArguments;
import com.company.fas.mcp.mcp.ToolSchema;

import java.util.Map;

/**
 * MCP tool {@code merge_request}: full details of one GitLab merge request.
 */
public final class MergeRequestTool implements McpTool {

    private final GitlabClient client;

    public MergeRequestTool(GitlabClient client) {
        this.client = client;
    }

    @Override
    public String name() {
        return "merge_request";
    }

    @Override
    public String description() {
        return "Get full details of one GitLab merge request by iid: title, description, state, source and target branches, merge status, reviewers, pipeline and web url. The iid comes from the merge_requests tool.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchema.object()
                .property("project", ToolSchema.string("Project id (number) or path 'group/sub/project'"))
                .property("iid", ToolSchema.integer("Merge request iid (the number shown in the MR URL, e.g. 17)"))
                .required("project", "iid")
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        String project = args.requireString("project");
        long iid = GitlabToolArgs.iid(args);
        return client.mergeRequest(project, iid);
    }
}
