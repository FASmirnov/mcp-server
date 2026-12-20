package com.company.fas.mcp.mcp;

import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.util.Json;
import com.fasterxml.jackson.core.type.TypeReference;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Holds all registered MCP tools and converts them into MCP SDK specifications.
 *
 * <p>The registry is the single place where tool failures are converted into MCP results:
 * a failing tool never crashes the server process and never leaks credentials.
 */
public final class ToolRegistry {

    private static final Logger log = LoggerFactory.getLogger(ToolRegistry.class);

    private final List<McpTool> tools = new ArrayList<>();
    private final Map<String, McpTool> byName = new LinkedHashMap<>();

    public void register(McpTool tool) {
        if (tool == null) {
            throw new IllegalArgumentException("tool must not be null");
        }
        if (byName.containsKey(tool.name())) {
            throw new IllegalArgumentException("Duplicate MCP tool: " + tool.name());
        }
        byName.put(tool.name(), tool);
        tools.add(tool);
    }

    public List<McpTool> tools() {
        return List.copyOf(tools);
    }

    public List<String> toolNames() {
        return tools.stream().map(McpTool::name).toList();
    }

    public McpTool find(String name) {
        return byName.get(name);
    }

    public List<McpServerFeatures.SyncToolSpecification> toSpecifications() {
        List<McpServerFeatures.SyncToolSpecification> specifications = new ArrayList<>();
        for (McpTool tool : tools) {
            McpSchema.Tool schema = McpSchema.Tool.builder(tool.name())
                    .description(tool.description())
                    .inputSchema(tool.inputSchema())
                    .annotations(McpSchema.ToolAnnotations.builder()
                            .title(tool.name())
                            .readOnlyHint(true)
                            .destructiveHint(false)
                            .idempotentHint(true)
                            .openWorldHint(true)
                            .build())
                    .build();
            specifications.add(McpServerFeatures.SyncToolSpecification.builder()
                    .tool(schema)
                    .callHandler((exchange, request) -> invoke(tool.name(), request.arguments()))
                    .build());
        }
        return specifications;
    }

    /**
     * Executes a tool by name and converts the outcome into an MCP {@link McpSchema.CallToolResult}.
     */
    public McpSchema.CallToolResult invoke(String toolName, Map<String, Object> arguments) {
        McpTool tool = byName.get(toolName);
        if (tool == null) {
            return error("Неизвестный инструмент: " + toolName + ". Доступные инструменты: " + String.join(", ", byName.keySet()) + ".");
        }

        long startedAt = System.nanoTime();
        try {
            Object result = tool.call(arguments);
            long durationMs = (System.nanoTime() - startedAt) / 1_000_000;
            String json = Json.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(result);
            log.info("MCP tool {} completed in {} ms", toolName, durationMs);
            return McpSchema.CallToolResult.builder()
                    .addContent(new McpSchema.TextContent(json))
                    .structuredContent(toStructured(result))
                    .isError(false)
                    .build();
        } catch (FasMcpException e) {
            long durationMs = (System.nanoTime() - startedAt) / 1_000_000;
            log.warn("MCP tool {} failed after {} ms: {}", toolName, durationMs, e.toAgentMessage());
            return error(e.toAgentMessage());
        } catch (Exception e) {
            long durationMs = (System.nanoTime() - startedAt) / 1_000_000;
            log.error("MCP tool {} failed unexpectedly after {} ms", toolName, durationMs, e);
            return error("INTERNAL_ERROR: Внутренняя ошибка сервера при выполнении инструмента " + toolName
                    + ". Подробности доступны в логах сервера.");
        }
    }

    private McpSchema.CallToolResult error(String message) {
        return McpSchema.CallToolResult.builder()
                .addContent(new McpSchema.TextContent(message))
                .isError(true)
                .build();
    }

    private Object toStructured(Object result) {
        if (result == null) {
            return Map.of();
        }
        if (result instanceof Map<?, ?>) {
            return result;
        }
        try {
            return Json.MAPPER.convertValue(result, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            log.debug("Result of tool could not be converted to structured content: {}", e.getMessage());
            return Map.of("result", String.valueOf(result));
        }
    }

    /**
     * Validates tool names against the MCP naming rules used by the SDK.
     */
    public void validateToolNames() {
        for (McpTool tool : tools) {
            if (tool.name() == null || !tool.name().matches("[a-zA-Z0-9_-]{1,128}")) {
                throw new IllegalStateException("Недопустимое имя MCP-инструмента: " + tool.name());
            }
        }
    }
}
