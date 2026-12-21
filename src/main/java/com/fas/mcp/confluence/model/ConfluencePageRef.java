package com.company.fas.mcp.confluence.model;

/**
 * Page reference used for ancestors and children.
 */
public record ConfluencePageRef(String pageId, String title, String url, String status) {
}
