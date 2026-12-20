package com.company.fas.mcp.bitbucket.connector;

import com.company.fas.mcp.connector.ConnectorFactory;
import com.company.fas.mcp.connector.ConnectorRuntime;
import com.company.fas.mcp.connector.ConnectorInstance;
import com.company.fas.mcp.connector.ConnectorValidation;
import com.company.fas.mcp.connector.AuthMethod;
import com.company.fas.mcp.connector.CredentialMaterial;
import com.company.fas.mcp.connector.ConnectorDescriptor;

import com.company.fas.mcp.bitbucket.BitbucketApi;
import com.company.fas.mcp.bitbucket.BitbucketClient;
import com.company.fas.mcp.bitbucket.tools.BitbucketTools;
import com.company.fas.mcp.bitbucket.cloud.BitbucketCloudClient;
import com.company.fas.mcp.common.exception.AtlassianService;
import com.company.fas.mcp.common.http.HttpClientFactory;
import com.company.fas.mcp.common.http.HttpResult;
import com.company.fas.mcp.common.http.HttpSettings;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.common.util.Json;
import com.company.fas.mcp.config.ConfigException;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.mcp.McpTool;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Connector factory for Bitbucket: Data Center / Server ({@code /rest/api/1.0})
 * and Cloud ({@code /2.0}).
 */
public final class BitbucketConnectorFactory implements ConnectorFactory {

    private static final Set<String> API_VERSIONS = Set.of("auto", "1.0", "2.0");
    private static final Set<AuthMethod> AUTH_METHODS = Set.of(AuthMethod.PAT, AuthMethod.USERNAME_PASSWORD);
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);

    private final ConnectorDescriptor descriptor = new ConnectorDescriptor(
            "bitbucket",
            "Bitbucket",
            "Bitbucket Data Center и Cloud: проекты/workspaces, репозитории, pull request'ы и коммиты (read-only).",
            true,
            List.of(AuthMethod.PAT, AuthMethod.USERNAME_PASSWORD),
            List.of("auto", "1.0", "2.0"),
            "auto",
            List.of("datacenter", "cloud"),
            Map.of("cloud", "https://api.bitbucket.org"));

    @Override
    public ConnectorDescriptor descriptor() {
        return descriptor;
    }

    @Override
    public void validate(ConnectorInstance instance) {
        ConnectorValidation.validateBase(instance, API_VERSIONS, AUTH_METHODS, DEFAULT_TIMEOUT);
        ConnectorValidation.validateDeployment(instance, Set.of("datacenter", "cloud"));
        String apiVersion = effectiveApiVersion(instance);
        boolean cloud = ConnectorValidation.isCloud(instance);
        if (cloud && !"2.0".equals(apiVersion)) {
            throw new ConfigException("api-version: для Bitbucket Cloud поддерживается только 2.0");
        }
        if (!cloud && !"1.0".equals(apiVersion)) {
            throw new ConfigException("api-version: для Bitbucket Data Center поддерживается только 1.0");
        }
    }

    @Override
    public ConnectorRuntime create(ConnectorInstance instance, CredentialMaterial credentials,
                                   HttpSettings http, Limits limits, String userAgent) {
        HttpSettings settings = http.withRequestTimeout(instance.timeout() == null ? DEFAULT_TIMEOUT : instance.timeout());
        java.net.http.HttpClient httpClient = HttpClientFactory.create(settings, instance.sslVerify());
        ReadOnlyHttpClient readOnlyHttpClient = new ReadOnlyHttpClient(
                httpClient,
                instance.baseUrl(),
                ConnectorValidation.authProvider(instance, credentials),
                AtlassianService.BITBUCKET,
                settings,
                userAgent);
        boolean cloud = ConnectorValidation.isCloud(instance);
        BitbucketApi api = cloud ? new BitbucketCloudClient(readOnlyHttpClient) : new BitbucketClient(readOnlyHttpClient);
        List<McpTool> tools = BitbucketTools.create(api, limits);
        Supplier<String> healthCheck = cloud
                ? () -> cloudHealthCheck(readOnlyHttpClient)
                : () -> dcHealthCheck(readOnlyHttpClient);
        return new BitbucketConnectorRuntime(instance, tools, readOnlyHttpClient, healthCheck);
    }

    private static String effectiveApiVersion(ConnectorInstance instance) {
        String apiVersion = instance.apiVersion() == null ? "" : instance.apiVersion().trim();
        if (apiVersion.isEmpty() || "auto".equalsIgnoreCase(apiVersion)) {
            return ConnectorValidation.isCloud(instance) ? "2.0" : "1.0";
        }
        return apiVersion;
    }

    private static String dcHealthCheck(ReadOnlyHttpClient http) {
        HttpResult result = http.get("/rest/api/1.0/projects", Map.of("limit", "1"));
        try {
            JsonNode node = Json.MAPPER.readTree(result.body());
            int size = node.path("size").asInt(-1);
            return size >= 0 ? "OK: Bitbucket (" + size + " projects)" : "OK: Bitbucket";
        } catch (Exception e) {
            throw new ConfigException("Bitbucket вернул некорректный ответ.", e);
        }
    }

    private static String cloudHealthCheck(ReadOnlyHttpClient http) {
        HttpResult result = http.get("/2.0/user");
        try {
            JsonNode node = Json.MAPPER.readTree(result.body());
            String nickname = node.path("nickname").asText("");
            return nickname.isBlank() ? "OK: Bitbucket Cloud" : "OK: Bitbucket Cloud (" + nickname + ")";
        } catch (Exception e) {
            throw new ConfigException("Bitbucket вернул некорректный ответ.", e);
        }
    }
}
