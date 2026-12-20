package com.company.fas.mcp.confluence.tools;

import com.company.fas.mcp.confluence.ConfluenceClient;
import com.company.fas.mcp.confluence.model.ConfluencePage;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolArguments;
import com.company.fas.mcp.mcp.ToolSchema;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MCP tool {@code get_page}: page content converted to Markdown.
 */
public final class GetPageTool implements McpTool {

    private final ConfluenceClient client;

    public GetPageTool(ConfluenceClient client) {
        this.client = client;
    }

    @Override
    public String name() {
        return "get_page";
    }

    @Override
    public String description() {
        return "Read a Confluence page by id. The body is converted from storage format to Markdown (headings, lists, tables, links, macros). Optionally includes parent and child pages.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchema.object()
                .property("page_id", ToolSchema.string("Confluence page id, e.g. 123456"))
                .property("include_ancestors", ToolSchema.booleanSchema("Include the chain of parent pages, default false"))
                .property("include_children", ToolSchema.booleanSchema("Include direct child pages, default false"))
                .required("page_id")
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        String pageId = args.requireString("page_id");
        boolean includeAncestors = args.optionalBoolean("include_ancestors", false);
        boolean includeChildren = args.optionalBoolean("include_children", false);

        ConfluencePage page = client.getPage(pageId, includeAncestors, includeChildren);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("page", page);
        return result;
    }
}
