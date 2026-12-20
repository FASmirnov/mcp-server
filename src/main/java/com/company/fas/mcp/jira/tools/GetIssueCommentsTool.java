package com.company.fas.mcp.jira.tools;

import com.company.fas.mcp.common.model.PageResult;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.jira.JiraClient;
import com.company.fas.mcp.jira.model.JiraComment;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolArguments;
import com.company.fas.mcp.mcp.ToolSchema;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MCP tool {@code get_issue_comments}: paginated issue comments.
 */
public final class GetIssueCommentsTool implements McpTool {

    private final JiraClient client;
    private final Limits limits;

    public GetIssueCommentsTool(JiraClient client, Limits limits) {
        this.client = client;
        this.limits = limits;
    }

    @Override
    public String name() {
        return "get_issue_comments";
    }

    @Override
    public String description() {
        return "Get the comment thread of a Jira issue: who wrote what and when. Supports pagination.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchema.object()
                .property("issue_key", ToolSchema.string("Issue key, e.g. DEMO-123"))
                .property("max_results", ToolSchema.integer("Page size (1.." + limits.maxPageSize()
                        + "), default " + limits.defaultPageSize()))
                .property("start_at", ToolSchema.integer("Offset of the first comment, default 0"))
                .required("issue_key")
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        String issueKey = args.requireString("issue_key").toUpperCase();
        int maxResults = args.optionalInt("max_results", limits.defaultPageSize(), 1, limits.maxPageSize());
        int startAt = args.optionalInt("start_at", 0, 0, Integer.MAX_VALUE);

        PageResult<JiraComment> page = client.getComments(issueKey, startAt, maxResults);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("issue_key", issueKey);
        result.put("start_at", page.startAt());
        result.put("max_results", page.maxResults());
        result.put("total", page.total());
        result.put("has_more", page.hasMore());
        result.put("returned", page.items().size());
        result.put("comments", page.items());
        if (page.hasMore()) {
            result.put("next_start_at", page.startAt() + page.items().size());
        }
        return result;
    }
}
