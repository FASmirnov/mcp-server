package com.company.fas.mcp.confluence.tools;

import com.company.fas.mcp.common.model.PageResult;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.confluence.ConfluenceClient;
import com.company.fas.mcp.confluence.model.ConfluenceComment;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolArguments;
import com.company.fas.mcp.mcp.ToolSchema;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MCP tool {@code get_page_comments}: page comments.
 */
public final class GetPageCommentsTool implements McpTool {

    private final ConfluenceClient client;
    private final Limits limits;

    public GetPageCommentsTool(ConfluenceClient client, Limits limits) {
        this.client = client;
        this.limits = limits;
    }

    @Override
    public String name() {
        return "get_page_comments";
    }

    @Override
    public String description() {
        return "Get the comments on a Confluence page, converted to Markdown.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchema.object()
                .property("page_id", ToolSchema.string("Confluence page id"))
                .property("limit", ToolSchema.integer("Page size (1.." + limits.maxPageSize()
                        + "), default " + limits.defaultPageSize()))
                .property("start", ToolSchema.integer("Offset of the first comment, default 0"))
                .required("page_id")
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        String pageId = args.requireString("page_id");
        int limit = args.optionalInt("limit", limits.defaultPageSize(), 1, limits.maxPageSize());
        int start = args.optionalInt("start", 0, 0, Integer.MAX_VALUE);

        PageResult<ConfluenceComment> page = client.getComments(pageId, start, limit);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("page_id", pageId);
        result.put("start", page.startAt());
        result.put("limit", page.maxResults());
        result.put("has_more", page.hasMore());
        result.put("returned", page.items().size());
        result.put("comments", page.items());
        if (page.hasMore()) {
            result.put("next_start", page.startAt() + page.items().size());
        }
        return result;
    }
}
