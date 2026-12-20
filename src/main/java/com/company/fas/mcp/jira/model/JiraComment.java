package com.company.fas.mcp.jira.model;

/**
 * Jira issue comment.
 */
public record JiraComment(
        String id,
        JiraUser author,
        String created,
        String updated,
        String body) {
}
