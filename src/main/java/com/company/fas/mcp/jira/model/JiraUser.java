package com.company.fas.mcp.jira.model;

/**
 * Jira user reference. {@code emailAddress} may be missing when the instance hides emails.
 */
public record JiraUser(String name, String displayName, String emailAddress) {
}
