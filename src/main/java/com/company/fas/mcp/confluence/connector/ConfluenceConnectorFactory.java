package com.company.fas.mcp.confluence.connector;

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
import com.company.fas.mcp.confluence.ConfluenceApiVersionResolver;
import com.company.fas.mcp.confluence.ConfluenceClient;
import com.company.fas.mcp.confluence.ConfluenceEndpoints;
import com.company.fas.mcp.confluence.tools.ConfluenceTools;
import com.company.fas.mcp.mcp.McpTool;

import java.time.Duration;
import java.util.List;
import java.util.Set;

/**
 * Connector factory for Confluence Data Center.
 */
public final class ConfluenceConnectorFactory implements ConnectorFactory {

    private static final Set<String> API_VERSIONS = Set.of("auto", "v1", "1");
    private static final Set<AuthMethod> AUTH_METHODS = Set.of(AuthMethod.PAT, AuthMethod.USERNAME_PASSWORD);
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);

    private final ConnectorDescriptor descriptor = new ConnectorDescriptor(
            "confluence",
            "Confluence",
            "Confluence Data Center и Confluence Cloud: страницы, комментарии и пространства (read-only, Markdown).",
            true,
            List.of(AuthMethod.PAT, AuthMethod.USERNAME_PASSWORD),
            List.of("auto", "v1"),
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
            throw new ConfigException("api-version: допустимые значения: auto, v1");
        }
        if (ConnectorValidation.isCloud(instance) && instance.authMethod() != AuthMethod.USERNAME_PASSWORD) {
            throw new ConfigException("auth-method: для Confluence Cloud используйте логин (email) и API token.");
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
                confluenceBaseUrl(instance),
                auth,
                AtlassianService.CONFLUENCE,
                settings,
                userAgent);
        ConfluenceApiVersionResolver versionResolver = new ConfluenceApiVersionResolver(readOnlyHttpClient, instance.apiVersion());
        ConfluenceEndpoints endpoints = new ConfluenceEndpoints(versionResolver.resolve());
        ConfluenceClient confluenceClient = new ConfluenceClient(readOnlyHttpClient, endpoints, limits);
        List<McpTool> tools = ConfluenceTools.create(confluenceClient, limits);
        return new ConfluenceConnectorRuntime(instance, tools, confluenceClient, readOnlyHttpClient);
    }

    /**
     * Confluence Cloud serves the REST API under the {@code /wiki} context path. When the user
     * enters just the site root for a cloud deployment, append {@code /wiki} automatically.
     */
    static java.net.URI confluenceBaseUrl(ConnectorInstance instance) {
        java.net.URI baseUrl = instance.baseUrl();
        if (!ConnectorValidation.isCloud(instance) || baseUrl == null) {
            return baseUrl;
        }
        String path = baseUrl.getPath() == null ? "" : baseUrl.getPath();
        if (path.isEmpty() || "/".equals(path)) {
            String root = baseUrl.toString().replaceAll("/+$", "");
            return java.net.URI.create(root + "/wiki");
        }
        return baseUrl;
    }
}
