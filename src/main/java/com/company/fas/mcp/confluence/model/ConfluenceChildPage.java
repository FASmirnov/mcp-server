package com.company.fas.mcp.confluence.model;

/**
 * Child page with its nesting level.
 */
public record ConfluenceChildPage(
        String pageId,
        String title,
        String url,
        String status,
        int level) {
}
