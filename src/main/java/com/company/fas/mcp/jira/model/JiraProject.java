package com.company.fas.mcp.jira.model;

/**
 * Jira project visible to the authenticated user.
 */
public record JiraProject(
        String id,
        String key,
        String name,
        String description,
        String projectType,
        JiraUser lead) {
}
