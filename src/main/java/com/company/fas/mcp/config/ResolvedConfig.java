package com.company.fas.mcp.config;

import com.company.fas.mcp.common.http.HttpSettings;
import com.company.fas.mcp.confluence.ConfluenceConfig;
import com.company.fas.mcp.jira.JiraConfig;

import java.util.Optional;

/**
 * Validated, ready-to-use configuration.
 */
public record ResolvedConfig(
        ServerProperties.ServerSection server,
        Optional<JiraConfig> jira,
        Optional<ConfluenceConfig> confluence,
        HttpSettings http,
        Limits limits,
        LoggingConfig logging) {

    public boolean hasAnyModule() {
        return jira.isPresent() || confluence.isPresent();
    }
}
