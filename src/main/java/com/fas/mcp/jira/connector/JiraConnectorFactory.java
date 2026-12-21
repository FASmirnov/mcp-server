package com.fas.mcp.jira.connector;

import com.fas.mcp.connector.ConnectorFactory;
import com.fas.mcp.connector.ConnectorRuntime;
import com.fas.mcp.connector.ConnectorInstance;
import com.fas.mcp.connector.ConnectorValidation;
import com.fas.mcp.connector.AuthMethod;
import com.fas.mcp.connector.CredentialMaterial;
import com.fas.mcp.connector.ConnectorDescriptor;

import com.fas.mcp.common.auth.AuthProvider;
import com.fas.mcp.common.exception.AtlassianService;
import com.fas.mcp.common.http.HttpClientFactory;
import com.fas.mcp.common.http.HttpSettings;
import com.fas.mcp.common.http.ReadOnlyHttpClient;
import com.fas.mcp.config.ConfigException;
import com.fas.mcp.config.Limits;
import com.fas.mcp.jira.JiraApiVersionResolver;
import com.fas.mcp.jira.JiraClient;
import com.fas.mcp.jira.tools.JiraTools;
import com.fas.mcp.mcp.McpTool;

import java.time.Duration;
import java.util.List;
import java.util.Set;

/**
 * Connector factory for Jira Data Center.
 */
public final class JiraConnectorFactory implements ConnectorFactory {

    private static final Set<String> API_VERSIONS = Set.of("auto", "v2", "v3");
    private static final Set<AuthMethod> AUTH_METHODS = Set.of(AuthMethod.PAT, AuthMethod.USERNAME_PASSWORD);
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);

    private final ConnectorDescriptor descriptor = new ConnectorDescriptor(
            "jira",
            "Jira",
            "Jira Data Center и Jira Cloud: задачи, комментарии, связи и проекты (read-only).",
            true,
            List.of(AuthMethod.PAT, AuthMethod.USERNAME_PASSWORD),
            List.of("auto", "v2", "v3"),
            "auto",
            List.of("datacenter", "cloud"),
            java.util.Map.of(),
            java.util.Map.of("cloud", List.of(AuthMethod.USERNAME_PASSWORD)));

    @Override
    public ConnectorDescriptor descriptor() {
        return descriptor;
    }

    @Override
    public void validate(ConnectorInstance instance) {
        ConnectorValidation.validateBase(instance, API_VERSIONS, AUTH_METHODS, DEFAULT_TIMEOUT);
        ConnectorValidation.validateDeployment(instance, Set.of("datacenter", "cloud"));
        String apiVersion = instance.apiVersion() == null ? "" : instance.apiVersion().trim().toLowerCase(java.util.Locale.ROOT);
        if (!API_VERSIONS.contains(apiVersion)) {
            throw new ConfigException("api-version: допустимые значения: auto, v2, v3");
        }
        if (ConnectorValidation.isCloud(instance) && instance.authMethod() != AuthMethod.USERNAME_PASSWORD) {
            throw new ConfigException("auth-method: для Jira Cloud используйте логин (email) и API token.");
        }
    }

    @Override
    public ConnectorRuntime create(ConnectorInstance instance, CredentialMaterial credentials,
                                   HttpSettings http, Limits limits, String userAgent) {
        HttpSettings settings = http.withRequestTimeout(instance.timeout() == null ? DEFAULT_TIMEOUT : instance.timeout());
        java.net.http.HttpClient httpClient = HttpClientFactory.create(settings, instance.sslVerify());
        AuthProvider auth = ConnectorValidation.authProvider(instance, credentials);
        ReadOnlyHttpClient readOnlyHttpClient = new ReadOnlyHttpClient(
                httpClient,
                instance.baseUrl(),
                auth,
                AtlassianService.JIRA,
                settings,
                userAgent);
        boolean cloud = ConnectorValidation.isCloud(instance);
        JiraApiVersionResolver versionResolver = new JiraApiVersionResolver(readOnlyHttpClient, instance.apiVersion(), cloud);
        JiraClient jiraClient = new JiraClient(readOnlyHttpClient, versionResolver, cloud);
        List<McpTool> tools = JiraTools.create(jiraClient, limits);
        return new JiraConnectorRuntime(instance, tools, readOnlyHttpClient, jiraClient);
    }
}
