package com.company.fas.mcp.confluence.model;

/**
 * Page item returned by {@code search_pages}.
 */
public record ConfluencePageSummary(
        String pageId,
        String title,
        String spaceKey,
        String spaceName,
        String url,
        String status,
        Integer version,
        String lastModified,
        String author) {
}
