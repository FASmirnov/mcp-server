package com.company.fas.mcp.gitlab.connector;

import com.company.fas.mcp.connector.ConnectorRuntime;
import com.company.fas.mcp.connector.ConnectorInstance;

import com.company.fas.mcp.common.exception.ErrorCode;
import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.http.HttpResult;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.common.util.Json;
import com.company.fas.mcp.mcp.McpTool;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/**
 * Runtime for a configured GitLab connector.
 */
public final class GitlabConnectorRuntime implements ConnectorRuntime {

    private final ConnectorInstance instance;
    private final List<McpTool> tools;
    private final ReadOnlyHttpClient httpClient;

    GitlabConnectorRuntime(ConnectorInstance instance, List<McpTool> tools, ReadOnlyHttpClient httpClient) {
        this.instance = instance;
        this.tools = List.copyOf(tools);
        this.httpClient = httpClient;
    }

    @Override
    public ConnectorInstance instance() {
        return instance;
    }

    @Override
    public List<McpTool> tools() {
        return tools;
    }

    @Override
    public String healthCheck() {
        HttpResult result = httpClient.get("/api/v4/projects",
                Map.of("membership", "true", "simple", "true", "per_page", "1"));
        try {
            JsonNode node = Json.MAPPER.readTree(result.body());
            if (node.isArray() && !node.isEmpty()) {
                String path = node.get(0).path("path_with_namespace").asText("");
                return path.isBlank() ? "OK: GitLab" : "OK: GitLab (" + path + ")";
            }
            return "OK: GitLab (нет доступных проектов)";
        } catch (Exception e) {
            throw new FasMcpException(ErrorCode.GITLAB_INVALID_RESPONSE,
                    "GitLab вернул некорректный ответ.", e);
        }
    }

    @Override
    public void close() {
        httpClient.shutdown();
    }
}
