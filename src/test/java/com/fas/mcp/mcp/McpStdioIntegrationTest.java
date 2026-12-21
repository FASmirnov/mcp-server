package com.company.fas.mcp.mcp;

import com.company.fas.mcp.application.ApplicationConfig;
import com.company.fas.mcp.config.ConfigLoader;
import com.company.fas.mcp.config.ConfigValidator;
import com.company.fas.mcp.config.ResolvedConfig;
import com.company.fas.mcp.testutil.MockAtlassianServer;
import com.company.fas.mcp.testutil.TestSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end MCP protocol test over real STDIO-style streams:
 * initialize, notifications/initialized, tools/list, tools/call.
 */
class McpStdioIntegrationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private MockAtlassianServer atlassian;
    private McpServerFactory.Handle handle;
    private BufferedWriter toServer;
    private BlockingQueue<JsonNode> responses;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() throws Exception {
        atlassian = new MockAtlassianServer();
        atlassian.respond("/rest/api/2/search", 200, TestSupport.fixture("jira/search-response.json"));
        atlassian.respond("/rest/api/content/search", 200, TestSupport.fixture("confluence/search-response.json"));

        Path file = tempDir.resolve("application.yml");
        Files.writeString(file, """
                server:
                  name: fas-mcp
                  version: 0.1.0
                jira:
                  enabled: true
                  base-url: %s
                  api-version: v2
                  pat: ${JIRA_PAT}
                confluence:
                  enabled: true
                  base-url: %s
                  api-version: v1
                  pat: ${CONFLUENCE_PAT}
                """.formatted(atlassian.baseUrl(), atlassian.baseUrl()));

        ConfigLoader.LoadResult loaded = ConfigLoader.load(file,
                Map.of("JIRA_PAT", TestSupport.TEST_TOKEN, "CONFLUENCE_PAT", TestSupport.TEST_TOKEN), Map.of());
        ResolvedConfig resolved = ConfigValidator.validate(loaded.properties(), loaded.unresolvedPlaceholders());
        ApplicationConfig applicationConfig = new ApplicationConfig(resolved);
        applicationConfig.initialize();

        PipedOutputStream clientToServer = new PipedOutputStream();
        PipedInputStream serverInput = new PipedInputStream(clientToServer, 64 * 1024);
        PipedInputStream clientInput = new PipedInputStream(64 * 1024);
        PipedOutputStream serverOutput = new PipedOutputStream(clientInput);

        toServer = new BufferedWriter(new OutputStreamWriter(clientToServer, StandardCharsets.UTF_8));
        responses = new LinkedBlockingQueue<>();

        handle = McpServerFactory.create(applicationConfig, serverInput, serverOutput);

        BufferedReader fromServer = new BufferedReader(new InputStreamReader(clientInput, StandardCharsets.UTF_8));
        Thread reader = new Thread(() -> {
            try {
                String line;
                while ((line = fromServer.readLine()) != null) {
                    responses.add(MAPPER.readTree(line));
                }
            } catch (IOException ignored) {
                // Stream closed at the end of the test.
            }
        }, "test-stdio-reader");
        reader.setDaemon(true);
        reader.start();
    }

    @AfterEach
    void tearDown() throws Exception {
        try {
            handle.server().closeGracefully();
        } catch (RuntimeException ignored) {
            // Already closed.
        }
        atlassian.close();
    }

    private JsonNode awaitResponse(long timeoutSeconds) throws InterruptedException {
        JsonNode response = responses.poll(timeoutSeconds, TimeUnit.SECONDS);
        assertNotNull(response, "No MCP response received");
        return response;
    }

    /**
     * The STDIO transport reads one JSON-RPC message per line, so messages are always
     * serialized compactly onto a single line.
     */
    private void send(Object message) throws IOException {
        toServer.write(MAPPER.writeValueAsString(message));
        toServer.write("\n");
        toServer.flush();
    }

    private static Map<String, Object> request(Object id, String method, Map<String, Object> params) {
        Map<String, Object> message = new java.util.LinkedHashMap<>();
        message.put("jsonrpc", "2.0");
        if (id != null) {
            message.put("id", id);
        }
        message.put("method", method);
        if (params != null) {
            message.put("params", params);
        }
        return message;
    }

    private static Map<String, Object> toolCall(String name, Map<String, Object> arguments) {
        return Map.of("name", name, "arguments", arguments);
    }

    private JsonNode initialize() throws Exception {
        send(request(1, "initialize", Map.of(
                "protocolVersion", "2024-11-05",
                "capabilities", Map.of(),
                "clientInfo", Map.of("name", "junit", "version", "1.0"))));
        JsonNode response = awaitResponse(10);
        send(request(null, "notifications/initialized", null));
        return response;
    }

    @Test
    void completesMcpHandshake() throws Exception {
        JsonNode response = initialize();

        assertEquals("2.0", response.get("jsonrpc").asText());
        assertEquals(1, response.get("id").asInt());
        JsonNode result = response.get("result");
        assertEquals("fas-mcp", result.get("serverInfo").get("name").asText());
        assertEquals("0.1.0", result.get("serverInfo").get("version").asText());
        assertNotNull(result.get("protocolVersion"));
        assertTrue(result.get("capabilities").has("tools"));
        assertTrue(result.get("instructions").asText().contains("search_issues"));
    }

    @Test
    void listsAllTools() throws Exception {
        initialize();
        send(request(2, "tools/list", null));
        JsonNode response = awaitResponse(10);

        JsonNode tools = response.get("result").get("tools");
        assertEquals(10, tools.size(), tools.toString());
        assertTrue(tools.toString().contains("search_issues"));
        assertTrue(tools.toString().contains("get_page"));
        for (JsonNode tool : tools) {
            assertTrue(tool.has("inputSchema"), tool.get("name").asText());
            assertEquals("object", tool.get("inputSchema").get("type").asText());
        }
    }

    @Test
    void callsToolAndReturnsContent() throws Exception {
        initialize();
        send(request(3, "tools/call", toolCall("search_issues",
                Map.of("jql", "project = DEMO", "max_results", 2))));
        JsonNode response = awaitResponse(10);

        JsonNode result = response.path("result");
        assertFalse(result.path("isError").asBoolean(), result.toString());
        String text = result.path("content").get(0).path("text").asText();
        assertTrue(text.contains("DEMO-1"), text);
        assertTrue(text.contains("Требования к личному кабинету"), text);
        assertEquals(3, result.path("structuredContent").path("total").asInt());
    }

    @Test
    void handlesConfluenceToolCall() throws Exception {
        initialize();
        send(request(4, "tools/call", toolCall("search_pages",
                Map.of("cql", "type = page", "limit", 2))));
        JsonNode response = awaitResponse(10);

        JsonNode result = response.get("result");
        assertFalse(result.path("isError").asBoolean(), result.toString());
        assertTrue(result.path("content").get(0).path("text").asText().contains("123456"));
    }

    /**
     * Missing required arguments are rejected by the SDK schema validation and reported back as
     * a tool error result. The server must survive it and keep serving subsequent requests.
     */
    @Test
    void rejectsInvalidArgumentsWithoutCrashing() throws Exception {
        initialize();
        send(request(5, "tools/call", toolCall("search_issues", Map.of())));
        JsonNode response = awaitResponse(10);

        JsonNode result = response.path("result");
        assertTrue(result.path("isError").asBoolean(), response.toString());
        assertTrue(result.path("content").get(0).path("text").asText().toLowerCase().contains("jql"),
                result.path("content").get(0).path("text").asText());

        // The server must still answer subsequent requests.
        send(request(6, "tools/list", null));
        JsonNode next = awaitResponse(10);
        assertEquals(10, next.get("result").get("tools").size());
    }

    /**
     * A call to a tool that does not exist (for example a mutating {@code create_issue})
     * must be rejected and must not return any data.
     */
    @Test
    void handlesUnknownToolGracefully() throws Exception {
        initialize();
        send(request(7, "tools/call", toolCall("create_issue",
                Map.of("summary", "should not exist"))));
        JsonNode response = awaitResponse(10);

        assertTrue(response.has("error"), response.toString());
        assertFalse(response.has("result"), response.toString());
        assertTrue(response.path("error").path("message").asText().toLowerCase().contains("unknown tool"),
                response.path("error").path("message").asText());

        send(request(9, "tools/list", null));
        assertEquals(10, awaitResponse(10).get("result").get("tools").size());
    }

    @Test
    void neverExposesMutatingTools() throws Exception {
        initialize();
        send(request(8, "tools/list", null));
        JsonNode tools = awaitResponse(10).get("result").get("tools");

        for (JsonNode tool : tools) {
            String name = tool.get("name").asText().toLowerCase();
            assertFalse(name.matches(".*(create|update|delete|remove|transition|comment_issue|post).*"),
                    "Mutating tool exposed: " + name);
            assertEquals(true, tool.get("annotations").get("readOnlyHint").asBoolean(), name);
        }
    }
}
