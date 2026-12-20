package com.company.fas.mcp.bitbucket.connector;

import com.company.fas.mcp.connector.ConnectorRuntime;
import com.company.fas.mcp.connector.ConnectorInstance;

import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.mcp.McpTool;

import java.util.List;
import java.util.function.Supplier;

/**
 * Runtime for a configured Bitbucket connector (Data Center or Cloud).
 */
public final class BitbucketConnectorRuntime implements ConnectorRuntime {

    private final ConnectorInstance instance;
    private final List<McpTool> tools;
    private final ReadOnlyHttpClient httpClient;
    private final Supplier<String> healthCheck;

    BitbucketConnectorRuntime(ConnectorInstance instance, List<McpTool> tools,
                              ReadOnlyHttpClient httpClient, Supplier<String> healthCheck) {
        this.instance = instance;
        this.tools = List.copyOf(tools);
        this.httpClient = httpClient;
        this.healthCheck = healthCheck;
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
        return healthCheck.get();
    }

    @Override
    public void close() {
        httpClient.shutdown();
    }
}
