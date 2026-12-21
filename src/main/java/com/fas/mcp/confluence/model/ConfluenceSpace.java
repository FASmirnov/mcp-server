package com.company.fas.mcp.confluence.model;

/**
 * Confluence space visible to the authenticated user.
 */
public record ConfluenceSpace(
        String spaceKey,
        String name,
        String description,
        String type,
        String homepageId) {
}
