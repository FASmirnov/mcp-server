package com.company.fas.mcp.jira.model;

import java.util.List;

/**
 * Full issue representation returned by {@code get_issue}.
 */
public record JiraIssueDetails(
        String key,
        String summary,
        String description,
        NamedRef status,
        NamedRef priority,
        NamedRef issueType,
        JiraUser assignee,
        JiraUser reporter,
        JiraUser creator,
        String created,
        String updated,
        String dueDate,
        JiraProjectRef project,
        List<String> labels,
        List<String> components,
        List<String> fixVersions,
        List<String> versions,
        NamedRef resolution,
        String environment,
        JiraIssueRef parent,
        List<JiraIssueRef> subtasks,
        List<JiraIssueLink> links,
        List<JiraCustomField> customFields) {
}
