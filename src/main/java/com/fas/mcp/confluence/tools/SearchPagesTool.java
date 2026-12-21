package com.company.fas.mcp.confluence.tools;

import com.company.fas.mcp.common.model.PageResult;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.confluence.ConfluenceClient;
import com.company.fas.mcp.confluence.model.ConfluencePageSummary;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolArguments;
import com.company.fas.mcp.mcp.ToolSchema;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MCP tool {@code search_pages}: CQL search over Confluence pages.
 */
public final class SearchPagesTool implements McpTool {

    private final ConfluenceClient client;
    private final Limits limits;

    public SearchPagesTool(ConfluenceClient client, Limits limits) {
        this.client = client;
        this.limits = limits;
    }

    @Override
    public String name() {
        return "search_pages";
    }

    @Override
    public String description() {
        return "Search Confluence pages with a CQL query, for example 'space = DOCS AND text ~ install'. Returns page ids, titles, links, status and authorship metadata.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchema.object()
                .property("cql", ToolSchema.string("CQL query, e.g. 'type = page AND text ~ \"requirements\"'"))
                .property("space_key", ToolSchema.string("Optional space key to restrict the search"))
                .property("limit", ToolSchema.integer("Page size (1.." + limits.maxPageSize()
                        + "), default " + limits.defaultPageSize()))
                .property("start", ToolSchema.integer("Offset of the first result, default 0"))
                .required("cql")
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        String cql = args.requireString("cql");
        String spaceKey = args.optionalString("space_key");
        int limit = args.optionalInt("limit", limits.defaultPageSize(), 1, limits.maxPageSize());
        int start = args.optionalInt("start", 0, 0, Integer.MAX_VALUE);

        PageResult<ConfluencePageSummary> page = client.search(cql, spaceKey, start, limit);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("cql", cql);
        result.put("space_key", spaceKey);
        result.put("start", page.startAt());
        result.put("limit", page.maxResults());
        result.put("total", page.total());
        result.put("has_more", page.hasMore());
        result.put("returned", page.items().size());
        result.put("pages", page.items());
        if (page.hasMore()) {
            result.put("next_start", page.startAt() + page.items().size());
        }
        return result;
    }
}
