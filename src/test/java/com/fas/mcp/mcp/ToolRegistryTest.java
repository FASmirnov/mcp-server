package com.company.fas.mcp.mcp;

import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.exception.ErrorCode;
import com.company.fas.mcp.common.util.Json;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolRegistryTest {

    private static McpTool tool(String name, java.util.function.Function<Map<String, Object>, Object> handler) {
        return new McpTool() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public String description() {
                return "test tool " + name;
            }

            @Override
            public Map<String, Object> inputSchema() {
                return ToolSchema.object().property("query", ToolSchema.string("query")).required("query").build();
            }

            @Override
            public Object call(Map<String, Object> arguments) {
                return handler.apply(arguments);
            }
        };
    }

    @Test
    void registersToolsAndBuildsSpecifications() {
        ToolRegistry registry = new ToolRegistry();
        registry.register(tool("first_tool", args -> Map.of("ok", true)));
        registry.register(tool("second_tool", args -> Map.of("ok", true)));
        registry.validateToolNames();

        List<McpServerFeatures.SyncToolSpecification> specs = registry.toSpecifications();

        assertEquals(2, specs.size());
        McpSchema.Tool schema = specs.get(0).tool();
        assertEquals("first_tool", schema.name());
        assertEquals("test tool first_tool", schema.description());
        assertEquals("object", schema.inputSchema().get("type"));
        assertEquals(true, schema.annotations().readOnlyHint());
        assertEquals(false, schema.annotations().destructiveHint());
    }

    @Test
    void rejectsDuplicateTools() {
        ToolRegistry registry = new ToolRegistry();
        registry.register(tool("dup", args -> Map.of()));
        assertThrows(IllegalArgumentException.class, () -> registry.register(tool("dup", args -> Map.of())));
    }

    @Test
    void returnsStructuredContentAndText() {
        ToolRegistry registry = new ToolRegistry();
        registry.register(tool("ok_tool", args -> Map.of("value", 42, "query", args.get("query"))));

        McpSchema.CallToolResult result = registry.invoke("ok_tool", Map.of("query", "hello"));

        assertFalse(result.isError());
        assertEquals(1, result.content().size());
        assertTrue(result.structuredContent() instanceof Map);
        @SuppressWarnings("unchecked")
        Map<String, Object> structured = (Map<String, Object>) result.structuredContent();
        assertEquals(42, structured.get("value"));
        assertEquals("hello", structured.get("query"));
    }

    @Test
    void convertsExpectedErrorsToAgentMessages() {
        ToolRegistry registry = new ToolRegistry();
        registry.register(tool("failing_tool", args -> {
            throw new FasMcpException(ErrorCode.JIRA_ACCESS_DENIED,
                    "Пользователь не имеет доступа к запрашиваемому ресурсу Jira.");
        }));

        McpSchema.CallToolResult result = registry.invoke("failing_tool", Map.of());

        assertTrue(result.isError());
        String text = ((McpSchema.TextContent) result.content().get(0)).text();
        assertTrue(text.startsWith("JIRA_ACCESS_DENIED: "), text);
    }

    @Test
    void hidesInternalDetailsOfUnexpectedErrors() {
        ToolRegistry registry = new ToolRegistry();
        registry.register(tool("crashing_tool", args -> {
            throw new IllegalStateException("secret internal detail");
        }));

        McpSchema.CallToolResult result = registry.invoke("crashing_tool", Map.of());

        assertTrue(result.isError());
        String text = ((McpSchema.TextContent) result.content().get(0)).text();
        assertFalse(text.contains("secret internal detail"), text);
        assertTrue(text.startsWith("INTERNAL_ERROR"), text);
    }

    @Test
    void reportsUnknownTool() {
        ToolRegistry registry = new ToolRegistry();
        registry.register(tool("known_tool", args -> Map.of()));

        McpSchema.CallToolResult result = registry.invoke("unknown_tool", Map.of());

        assertTrue(result.isError());
        String text = ((McpSchema.TextContent) result.content().get(0)).text();
        assertTrue(text.contains("known_tool"), text);
    }

    @Test
    void rejectsInvalidToolNames() {
        ToolRegistry registry = new ToolRegistry();
        registry.register(tool("Bad Name!", args -> Map.of()));
        assertThrows(IllegalStateException.class, registry::validateToolNames);
    }

    @Test
    void serializesResultAsPrettyJson() {
        ToolRegistry registry = new ToolRegistry();
        registry.register(tool("json_tool", args -> Map.of("items", List.of("a", "b"))));

        McpSchema.CallToolResult result = registry.invoke("json_tool", Map.of());
        String text = ((McpSchema.TextContent) result.content().get(0)).text();

        assertNotNull(Json.MAPPER);
        assertTrue(text.contains("\"items\""), text);
        assertTrue(text.contains("\n"), "Pretty printed JSON expected");
    }
}
