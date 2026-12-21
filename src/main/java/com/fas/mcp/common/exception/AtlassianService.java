package com.company.fas.mcp.common.exception;

/**
 * Atlassian product a request is addressed to. Used to build service-specific error codes and messages.
 */
public enum AtlassianService {

    JIRA("Jira", "JIRA"),
    CONFLUENCE("Confluence", "CONFLUENCE"),
    BITBUCKET("Bitbucket", "BITBUCKET"),
    GITLAB("GitLab", "GITLAB");

    private final String displayName;
    private final String codePrefix;

    AtlassianService(String displayName, String codePrefix) {
        this.displayName = displayName;
        this.codePrefix = codePrefix;
    }

    public String displayName() {
        return displayName;
    }

    public String codePrefix() {
        return codePrefix;
    }
}
