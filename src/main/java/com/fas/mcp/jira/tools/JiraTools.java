package com.company.fas.mcp.jira.tools;

import com.company.fas.mcp.jira.JiraClient;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.mcp.McpTool;

import java.util.List;

/**
 * Factory for the read-only Jira MCP tools.
 */
public final class JiraTools {

    private JiraTools() {
    }

    public static List<McpTool> create(JiraClient client, Limits limits) {
        return List.of(
                new SearchIssuesTool(client, limits),
                new GetIssueTool(client),
                new GetIssueCommentsTool(client, limits),
                new GetIssueLinksTool(client),
                new GetProjectsTool(client));
    }
}
