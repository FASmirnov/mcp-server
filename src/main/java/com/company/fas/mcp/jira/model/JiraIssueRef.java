package com.company.fas.mcp.jira.model;

/**
 * Compact reference to another issue (parent, sub-task, linked issue).
 */
public record JiraIssueRef(String key, String summary, NamedRef status) {
}
