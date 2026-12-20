package com.company.fas.mcp.jira.connector;

import com.company.fas.mcp.connector.ConnectorFactory;
import com.company.fas.mcp.connector.ConnectorRuntime;
import com.company.fas.mcp.connector.ConnectorInstance;
import com.company.fas.mcp.connector.ConnectorValidation;
import com.company.fas.mcp.connector.AuthMethod;
import com.company.fas.mcp.connector.CredentialMaterial;
import com.company.fas.mcp.connector.ConnectorDescriptor;

import com.company.fas.mcp.common.auth.AuthProvider;
import com.company.fas.mcp.common.exception.AtlassianService;
import com.company.fas.mcp.common.http.HttpClientFactory;
import com.company.fas.mcp.common.http.HttpSettings;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.config.ConfigException;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.jira.JiraApiVersionResolver;
import com.company.fas.mcp.jira.JiraClient;
import com.company.fas.mcp.jira.tools.JiraTools;
import com.company.fas.mcp.mcp.McpTool;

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
