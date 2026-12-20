package com.company.fas.mcp.jira.tools;

import com.company.fas.mcp.jira.JiraClient;
import com.company.fas.mcp.jira.model.JiraIssueLink;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolArguments;
import com.company.fas.mcp.mcp.ToolSchema;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MCP tool {@code get_issue_links}: issue links.
 */
public final class GetIssueLinksTool implements McpTool {

    private final JiraClient client;

    public GetIssueLinksTool(JiraClient client) {
        this.client = client;
    }

    @Override
    public String name() {
        return "get_issue_links";
    }

    @Override
    public String description() {
        return "Get what a Jira issue is linked to: link type, direction, and the linked issue's key, summary and status.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchema.object()
                .property("issue_key", ToolSchema.string("Issue key, e.g. DEMO-123"))
                .required("issue_key")
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        String issueKey = args.requireString("issue_key").toUpperCase();

        List<JiraIssueLink> links = client.getLinks(issueKey);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("issue_key", issueKey);
        result.put("count", links.size());
        result.put("links", links);
        return result;
    }
}
