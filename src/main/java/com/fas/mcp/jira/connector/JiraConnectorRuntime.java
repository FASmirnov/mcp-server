package com.company.fas.mcp.jira.connector;

import com.company.fas.mcp.connector.ConnectorRuntime;
import com.company.fas.mcp.connector.ConnectorInstance;

import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.exception.ErrorCode;
import com.company.fas.mcp.common.http.HttpResult;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.common.util.Json;
import com.company.fas.mcp.jira.JiraClient;
import com.company.fas.mcp.jira.JiraEndpoints;
import com.company.fas.mcp.mcp.McpTool;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

/**
 * Runtime for a configured Jira Data Center connector.
 */
public final class JiraConnectorRuntime implements ConnectorRuntime {

    private final ConnectorInstance instance;
    private final List<McpTool> tools;
    private final ReadOnlyHttpClient httpClient;
    private final JiraClient jiraClient;

    JiraConnectorRuntime(ConnectorInstance instance, List<McpTool> tools,
                         ReadOnlyHttpClient httpClient, JiraClient jiraClient) {
        this.instance = instance;
        this.tools = List.copyOf(tools);
        this.httpClient = httpClient;
        this.jiraClient = jiraClient;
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
        JiraEndpoints endpoints = jiraClient.endpoints();
        HttpResult result = httpClient.get(endpoints.serverInfo());
        try {
            JsonNode node = Json.MAPPER.readTree(result.body());
            String title = node.path("serverTitle").asText("Jira");
            String version = node.path("version").asText("");
            return version.isBlank() ? "OK: " + title : "OK: " + title + " " + version;
        } catch (Exception e) {
            throw new FasMcpException(ErrorCode.JIRA_INVALID_RESPONSE,
                    "Jira вернула некорректный ответ serverInfo.", e);
        }
    }

    @Override
    public void close() {
        httpClient.shutdown();
    }
}
