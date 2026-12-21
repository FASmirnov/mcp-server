package com.company.fas.mcp.mcp;

import com.company.fas.mcp.application.ApplicationConfig;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;

/**
 * Builds the MCP server on top of the STDIO transport.
 *
 * <p>STDOUT is reserved for MCP JSON-RPC messages only. Logging is configured to go to STDERR
 * (see {@code logback.xml}), so no banner or diagnostic output pollutes the protocol stream.
 */
public final class McpServerFactory {

    private static final Logger log = LoggerFactory.getLogger(McpServerFactory.class);
    private static final int MAX_INBOUND_MESSAGE_BYTES = 16 * 1024 * 1024;

    private McpServerFactory() {
    }

    /**
     * Running MCP server together with a latch that fires when the client closes STDIN.
     */
    public record Handle(McpSyncServer server, CountDownLatch closed) {
    }

    public static Handle create(ApplicationConfig applicationConfig) {
        return create(applicationConfig, System.in, System.out);
    }

    /**
     * Testable variant: allows providing custom streams (e.g. in-memory pipes).
     */
    public static Handle create(ApplicationConfig applicationConfig, java.io.InputStream in, java.io.OutputStream out) {
        McpJsonMapper jsonMapper = McpJsonDefaults.getMapper();
        CountDownLatch closed = new CountDownLatch(1);
        EofDetectingInputStream stdin = new EofDetectingInputStream(in, closed::countDown);
        StdioServerTransportProvider transportProvider = new StdioServerTransportProvider(
                jsonMapper, stdin, out, MAX_INBOUND_MESSAGE_BYTES);

        ToolRegistry registry = applicationConfig.toolRegistry();

        McpSyncServer server = McpServer.sync(transportProvider)
                .serverInfo(applicationConfig.serverName(), applicationConfig.serverVersion())
                .jsonMapper(jsonMapper)
                .capabilities(McpSchema.ServerCapabilities.builder()
                        .tools(false)
                        .build())
                .instructions("Read-only MCP server for Jira Data Center and Confluence Data Center. "
                        + "Available tools: " + String.join(", ", registry.toolNames()) + ". "
                        + "The server never creates, updates or deletes Atlassian data.")
                .requestTimeout(Duration.ofMinutes(2))
                .tools(registry.toSpecifications())
                .build();

        log.info("MCP server initialized over STDIO with {} tool(s)", registry.tools().size());
        return new Handle(server, closed);
    }
}
