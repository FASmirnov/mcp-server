package com.fas.mcp.config;

import com.fas.mcp.common.http.HttpSettings;
import com.fas.mcp.confluence.ConfluenceConfig;
import com.fas.mcp.jira.JiraConfig;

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
