package com.company.fas.mcp.gitlab.connector;

import com.company.fas.mcp.connector.ConnectorFactory;
import com.company.fas.mcp.connector.ConnectorRuntime;
import com.company.fas.mcp.connector.ConnectorInstance;
import com.company.fas.mcp.connector.ConnectorValidation;
import com.company.fas.mcp.connector.AuthMethod;
import com.company.fas.mcp.connector.CredentialMaterial;
import com.company.fas.mcp.connector.ConnectorDescriptor;

import com.company.fas.mcp.common.auth.AuthProvider;
import com.company.fas.mcp.common.auth.SecretString;
import com.company.fas.mcp.common.exception.AtlassianService;
import com.company.fas.mcp.common.http.HttpClientFactory;
import com.company.fas.mcp.common.http.HttpSettings;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.config.ConfigException;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.gitlab.GitlabClient;
import com.company.fas.mcp.gitlab.tools.GitlabTools;
import com.company.fas.mcp.mcp.McpTool;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Connector factory for GitLab (gitlab.com and self-hosted instances, REST API v4).
 */
public final class GitlabConnectorFactory implements ConnectorFactory {

    private static final Set<String> API_VERSIONS = Set.of("v4", "4");
    private static final Set<AuthMethod> AUTH_METHODS = Set.of(AuthMethod.PAT);
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);

    private final ConnectorDescriptor descriptor = new ConnectorDescriptor(
            "gitlab",
            "GitLab",
            "GitLab (gitlab.com и self-hosted): проекты, issues, merge request'ы (read-only).",
            true,
            List.of(AuthMethod.PAT),
            List.of("v4"),
            "v4",
            List.of("self-hosted", "gitlab.com"),
            Map.of("gitlab.com", "https://gitlab.com"));

    @Override
    public ConnectorDescriptor descriptor() {
        return descriptor;
    }

    @Override
    public void validate(ConnectorInstance instance) {
        ConnectorValidation.validateBase(instance, API_VERSIONS, AUTH_METHODS, DEFAULT_TIMEOUT);
        String deployment = instance.deployment() == null ? "" : instance.deployment().trim();
        if (!deployment.isEmpty() && !Set.of("self-hosted", "gitlab.com").contains(deployment)) {
            throw new ConfigException("deployment: допустимые значения: self-hosted, gitlab.com");
        }
    }

    @Override
    public ConnectorRuntime create(ConnectorInstance instance, CredentialMaterial credentials,
                                   HttpSettings http, Limits limits, String userAgent) {
        HttpSettings settings = http.withRequestTimeout(instance.timeout() == null ? DEFAULT_TIMEOUT : instance.timeout());
        java.net.http.HttpClient httpClient = HttpClientFactory.create(settings, instance.sslVerify());
        if (credentials == null || !credentials.hasSecret()) {
            throw new ConfigException("Секрет не задан. Сохраните Personal Access Token GitLab.");
        }
        SecretString token = credentials.secret();
        ReadOnlyHttpClient readOnlyHttpClient = new ReadOnlyHttpClient(
                httpClient,
                instance.baseUrl(),
                AuthProvider.tokenHeader("PRIVATE-TOKEN", token),
                AtlassianService.GITLAB,
                settings,
                userAgent);
        GitlabClient gitlabClient = new GitlabClient(readOnlyHttpClient);
        List<McpTool> tools = GitlabTools.create(gitlabClient, limits);
        return new GitlabConnectorRuntime(instance, tools, readOnlyHttpClient);
    }
}
