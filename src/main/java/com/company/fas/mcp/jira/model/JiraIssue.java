package com.company.fas.mcp.jira.model;

import java.util.List;
import java.util.Map;

/**
 * Issue representation returned by {@code search_issues}.
 */
public record JiraIssue(
        String key,
        String summary,
        String description,
        NamedRef status,
        NamedRef priority,
        NamedRef issueType,
        JiraUser assignee,
        JiraUser reporter,
        String created,
        String updated,
        JiraProjectRef project,
        List<String> labels,
        List<String> components,
        List<String> fixVersions,
        Map<String, Object> additionalFields) {
}
