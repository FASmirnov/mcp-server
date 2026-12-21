package com.company.fas.mcp.confluence.model;

/**
 * Page comment.
 */
public record ConfluenceComment(
        String id,
        String author,
        String created,
        String body) {
}
