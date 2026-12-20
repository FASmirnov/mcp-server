package com.company.fas.mcp.jira.tools;

import com.company.fas.mcp.common.model.PageResult;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.jira.JiraClient;
import com.company.fas.mcp.jira.model.JiraIssue;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolArguments;
import com.company.fas.mcp.mcp.ToolSchema;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MCP tool {@code search_issues}: JQL search with pagination.
 */
public final class SearchIssuesTool implements McpTool {

    private final JiraClient client;
    private final Limits limits;

    public SearchIssuesTool(JiraClient client, Limits limits) {
        this.client = client;
        this.limits = limits;
    }

    @Override
    public String name() {
        return "search_issues";
    }

    @Override
    public String description() {
        return "Search Jira issues with a JQL query, for example 'project = DEMO AND status = Open'. Returns issue keys, summaries, statuses and other fields with pagination. Use this to find tasks before loading their full details.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchema.object()
                .property("jql", ToolSchema.string("JQL query, e.g. 'project = DEMO AND status = Open ORDER BY updated DESC'"))
                .property("max_results", ToolSchema.integer("Page size (1.." + limits.maxPageSize()
                        + "), default " + limits.defaultPageSize()))
                .property("start_at", ToolSchema.integer("Offset of the first result, default 0"))
                .property("fields", ToolSchema.stringArray("Additional Jira field ids to include, e.g. ['customfield_10010']"))
                .required("jql")
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        String jql = args.requireString("jql");
        int maxResults = args.optionalInt("max_results", limits.defaultPageSize(), 1, limits.maxPageSize());
        int startAt = args.optionalInt("start_at", 0, 0, Integer.MAX_VALUE);
        List<String> fields = args.optionalStringList("fields");

        PageResult<JiraIssue> page = client.search(jql, startAt, maxResults, fields);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("jql", jql);
        result.put("start_at", page.startAt());
        result.put("max_results", page.maxResults());
        result.put("total", page.total());
        result.put("has_more", page.hasMore());
        result.put("returned", page.items().size());
        result.put("issues", page.items());
        if (page.hasMore()) {
            result.put("next_start_at", page.startAt() + page.items().size());
        }
        return result;
    }
}
