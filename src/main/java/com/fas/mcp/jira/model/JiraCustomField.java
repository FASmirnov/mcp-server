package com.company.fas.mcp.jira.model;

/**
 * Custom (user defined) field value of a Jira issue.
 */
public record JiraCustomField(String id, String name, Object value) {
}
