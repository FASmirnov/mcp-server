package com.company.fas.mcp.jira.tools;

import com.company.fas.mcp.jira.JiraClient;
import com.company.fas.mcp.jira.model.JiraIssueDetails;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolArguments;
import com.company.fas.mcp.mcp.ToolSchema;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MCP tool {@code get_issue}: full issue details.
 */
public final class GetIssueTool implements McpTool {

    private final JiraClient client;

    public GetIssueTool(JiraClient client) {
        this.client = client;
    }

    @Override
    public String name() {
        return "get_issue";
    }

    @Override
    public String description() {
        return "Get complete details of a single Jira issue by its key (for example DEMO-123): description, status, assignee, reporter, dates, components, labels, links, sub-tasks and custom fields.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchema.object()
                .property("issue_key", ToolSchema.string("Issue key, e.g. DEMO-123"))
                .property("fields", ToolSchema.stringArray("Additional field ids to request, e.g. ['customfield_10010']"))
                .required("issue_key")
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        String issueKey = args.requireString("issue_key").toUpperCase();
        List<String> fields = args.optionalStringList("fields");

        JiraIssueDetails issue = client.getIssue(issueKey, fields);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("issue", issue);
        return result;
    }
}
