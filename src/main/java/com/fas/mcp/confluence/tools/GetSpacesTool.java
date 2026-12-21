package com.company.fas.mcp.confluence.tools;

import com.company.fas.mcp.common.model.PageResult;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.confluence.ConfluenceClient;
import com.company.fas.mcp.confluence.model.ConfluenceSpace;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolArguments;
import com.company.fas.mcp.mcp.ToolSchema;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MCP tool {@code get_spaces}: spaces visible to the authenticated user.
 */
public final class GetSpacesTool implements McpTool {

    private final ConfluenceClient client;
    private final Limits limits;

    public GetSpacesTool(ConfluenceClient client, Limits limits) {
        this.client = client;
        this.limits = limits;
    }

    @Override
    public String name() {
        return "get_spaces";
    }

    @Override
    public String description() {
        return "List the Confluence spaces (sections) visible to the current user: key, name, description, type and homepage. Supports pagination.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchema.object()
                .property("limit", ToolSchema.integer("Page size (1.." + limits.maxPageSize()
                        + "), default " + limits.defaultPageSize()))
                .property("start", ToolSchema.integer("Offset of the first space, default 0"))
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        int limit = args.optionalInt("limit", limits.defaultPageSize(), 1, limits.maxPageSize());
        int start = args.optionalInt("start", 0, 0, Integer.MAX_VALUE);

        PageResult<ConfluenceSpace> page = client.getSpaces(start, limit);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("start", page.startAt());
        result.put("limit", page.maxResults());
        result.put("has_more", page.hasMore());
        result.put("returned", page.items().size());
        result.put("spaces", page.items());
        if (page.hasMore()) {
            result.put("next_start", page.startAt() + page.items().size());
        }
        return result;
    }
}
