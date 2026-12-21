package com.company.fas.mcp.jira.tools;

import com.company.fas.mcp.jira.JiraClient;
import com.company.fas.mcp.jira.model.JiraProject;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolSchema;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MCP tool {@code get_projects}: projects visible to the authenticated user.
 */
public final class GetProjectsTool implements McpTool {

    private final JiraClient client;

    public GetProjectsTool(JiraClient client) {
        this.client = client;
    }

    @Override
    public String name() {
        return "get_projects";
    }

    @Override
    public String description() {
        return "List the Jira projects visible to the current user: key, name, description, type and lead.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchema.object().build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        List<JiraProject> projects = client.getProjects();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("count", projects.size());
        result.put("projects", projects);
        return result;
    }
}
