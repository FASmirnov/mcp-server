package com.company.fas.mcp.jira.model;

/**
 * Minimal Jira reference object with id and name (status, priority, issue type, resolution).
 */
public record NamedRef(String id, String name) {
}
