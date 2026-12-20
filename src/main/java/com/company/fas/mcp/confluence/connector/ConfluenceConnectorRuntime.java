package com.company.fas.mcp.confluence.connector;

import com.company.fas.mcp.connector.ConnectorRuntime;
import com.company.fas.mcp.connector.ConnectorInstance;

import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.confluence.ConfluenceClient;
import com.company.fas.mcp.mcp.McpTool;

import java.util.List;

/**
 * Runtime for a configured Confluence Data Center connector.
 */
public final class ConfluenceConnectorRuntime implements ConnectorRuntime {

    private final ConnectorInstance instance;
    private final List<McpTool> tools;
    private final ConfluenceClient confluenceClient;
    private final ReadOnlyHttpClient httpClient;

    ConfluenceConnectorRuntime(ConnectorInstance instance, List<McpTool> tools,
                               ConfluenceClient confluenceClient, ReadOnlyHttpClient httpClient) {
        this.instance = instance;
        this.tools = List.copyOf(tools);
        this.confluenceClient = confluenceClient;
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
        confluenceClient.getSpaces(0, 1);
        return "OK: Confluence";
    }

    @Override
    public void close() {
        httpClient.shutdown();
    }
}
