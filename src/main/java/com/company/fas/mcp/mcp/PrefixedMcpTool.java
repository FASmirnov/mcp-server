package com.company.fas.mcp.mcp;

import java.util.Map;

/**
 * Wraps a connector tool with an instance-scoped name so several configured
 * instances of the same connector can be exposed through one MCP server.
 */
public final class PrefixedMcpTool implements McpTool {

    private final String name;
    private final String description;
    private final Map<String, Object> inputSchema;
    private final McpTool delegate;

    public PrefixedMcpTool(String prefix, String connectorName, McpTool delegate) {
        if (prefix == null || prefix.isBlank()) {
            throw new IllegalArgumentException("Tool prefix must not be blank");
        }
        if (delegate == null) {
            throw new NullPointerException("delegate");
        }
        this.name = prefix + "_" + delegate.name();
        this.description = delegate.description() + " Connector instance: " + connectorName + ".";
        this.inputSchema = delegate.inputSchema();
        this.delegate = delegate;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public String description() {
        return description;
    }

    @Override
    public Map<String, Object> inputSchema() {
        return inputSchema;
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        return delegate.call(arguments);
    }
}
