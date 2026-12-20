package com.company.fas.mcp.jira.model;

/**
 * Link between two Jira issues.
 *
 * @param type           link type name, e.g. {@code Blocks}
 * @param direction      {@code outward} or {@code inward} relative to the requested issue
 * @param relation       link role text, e.g. {@code blocks} / {@code is blocked by}
 * @param linkedIssueKey key of the linked issue
 * @param summary        summary of the linked issue (may be {@code null})
 * @param status         status name of the linked issue (may be {@code null})
 */
public record JiraIssueLink(
        String type,
        String direction,
        String relation,
        String linkedIssueKey,
        String summary,
        String status) {
}
