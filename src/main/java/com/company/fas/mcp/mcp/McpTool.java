package com.company.fas.mcp.mcp;

import java.util.Map;

/**
 * A single MCP tool exposed by the server.
 *
 * <p>Implementations must stay READ ONLY: they may only query Atlassian REST APIs.
 */
public interface McpTool {

    /**
     * Unique tool name (snake_case), e.g. {@code search_issues}.
     */
    String name();

    /**
     * Human/LLM readable description of what the tool does and when to use it.
     */
    String description();

    /**
     * JSON Schema (object form) describing the tool input arguments.
     */
    Map<String, Object> inputSchema();

    /**
     * Executes the tool.
     *
     * @param arguments validated-free raw arguments from the MCP client
     * @return JSON-serializable result object (must be an object, not an array)
     * @throws com.company.fas.mcp.common.exception.FasMcpException with an agent-friendly message
     */
    Object call(Map<String, Object> arguments);
}
