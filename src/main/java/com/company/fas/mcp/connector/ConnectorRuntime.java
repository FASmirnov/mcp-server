package com.company.fas.mcp.connector;

import com.company.fas.mcp.mcp.McpTool;

import java.util.List;

/**
 * Running connector instance: owns clients and exposes the MCP tools it provides.
 */
public interface ConnectorRuntime {

    ConnectorInstance instance();

    List<McpTool> tools();

    /**
     * Performs a lightweight read-only request to verify connectivity and credentials.
     *
     * @return short human-readable status, e.g. {@code OK: Jira 9.12.1}
     */
    String healthCheck();

    default void close() {
    }
}
