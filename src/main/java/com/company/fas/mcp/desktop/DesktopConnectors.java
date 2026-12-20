package com.company.fas.mcp.desktop;

import com.company.fas.mcp.common.http.HttpSettings;
import com.company.fas.mcp.common.http.ProxySettings;
import com.company.fas.mcp.common.http.SslSettings;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.config.LoggingConfig;
import com.company.fas.mcp.config.ResolvedConfig;
import com.company.fas.mcp.config.ServerProperties;
import com.company.fas.mcp.bitbucket.connector.BitbucketConnectorFactory;
import com.company.fas.mcp.confluence.connector.ConfluenceConnectorFactory;
import com.company.fas.mcp.connector.ConnectorFactory;
import com.company.fas.mcp.connector.ConnectorManager;
import com.company.fas.mcp.connector.ConnectorStore;
import com.company.fas.mcp.connector.CredentialStore;
import com.company.fas.mcp.gitlab.connector.GitlabConnectorFactory;
import com.company.fas.mcp.jira.connector.JiraConnectorFactory;
import com.company.fas.mcp.connector.JsonConnectorStore;
import com.company.fas.mcp.connector.SystemCredentialStore;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Shared desktop-connector wiring for the JavaFX UI and STDIO MCP mode.
 */
public final class DesktopConnectors {

    private DesktopConnectors() {
    }

    public static List<ConnectorFactory> factories() {
        return List.of(new JiraConnectorFactory(), new ConfluenceConnectorFactory(),
                new BitbucketConnectorFactory(), new GitlabConnectorFactory());
    }

    public static ConnectorManager createManager(HttpSettings http, Limits limits, String userAgent) {
        return new ConnectorManager(
                factories(),
                List.of(),
                new JsonConnectorStore(),
                new SystemCredentialStore(),
                http,
                limits,
                userAgent);
    }

    public static ConnectorManager createManager() {
        return createManager(defaultHttpSettings(), defaultLimits(), "fas-mcp/0.1.0");
    }

    public static ConnectorManager createManager(ConnectorStore store, CredentialStore credentials,
                                                 HttpSettings http, Limits limits, String userAgent) {
        return new ConnectorManager(factories(), List.of(), store, credentials, http, limits, userAgent);
    }

    public static HttpSettings defaultHttpSettings() {
        Limits limits = defaultLimits();
        return new HttpSettings(
                Duration.ofSeconds(10),
                Duration.ofSeconds(30),
                limits.maxResponseBytes(),
                limits.maxRetries(),
                limits.maxRetryWait(),
                ProxySettings.disabled(),
                SslSettings.none());
    }

    public static Limits defaultLimits() {
        return new Limits(50, 200, 10 * 1024 * 1024, 200_000, 3, 200, 2, Duration.ofSeconds(10));
    }

    public static LoggingConfig defaultLogging() {
        return new LoggingConfig("INFO", true, null);
    }

    public static ResolvedConfig defaultResolvedConfig() {
        return new ResolvedConfig(
                new ServerProperties.ServerSection(null, null),
                Optional.empty(),
                Optional.empty(),
                defaultHttpSettings(),
                defaultLimits(),
                defaultLogging());
    }

    public static boolean hasEnabledConnectors() {
        return hasEnabledConnectors(new JsonConnectorStore());
    }

    public static boolean hasEnabledConnectors(ConnectorStore store) {
        return store.load().stream().anyMatch(com.company.fas.mcp.connector.ConnectorInstance::enabled);
    }

}
