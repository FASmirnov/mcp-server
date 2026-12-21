package com.company.fas.mcp.confluence.tools;

import com.company.fas.mcp.confluence.ConfluenceClient;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.mcp.McpTool;

import java.util.List;

/**
 * Factory for the read-only Confluence MCP tools.
 */
public final class ConfluenceTools {

    private ConfluenceTools() {
    }

    public static List<McpTool> create(ConfluenceClient client, Limits limits) {
        return List.of(
                new SearchPagesTool(client, limits),
                new GetPageTool(client),
                new GetPageChildrenTool(client, limits),
                new GetPageCommentsTool(client, limits),
                new GetSpacesTool(client, limits));
    }
}
