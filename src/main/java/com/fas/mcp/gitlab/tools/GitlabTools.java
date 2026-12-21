package com.company.fas.mcp.gitlab.tools;

import com.company.fas.mcp.gitlab.GitlabClient;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.mcp.McpTool;

import java.util.List;

/**
 * Factory for the read-only GitLab MCP tools (gitlab.com and self-hosted).
 */
public final class GitlabTools {

    private GitlabTools() {
    }

    public static List<McpTool> create(GitlabClient client, Limits limits) {
        return List.of(
                new ProjectsTool(client, limits),
                new IssuesTool(client, limits),
                new IssueTool(client),
                new IssueNotesTool(client, limits),
                new MergeRequestsTool(client, limits),
                new MergeRequestTool(client));
    }
}
