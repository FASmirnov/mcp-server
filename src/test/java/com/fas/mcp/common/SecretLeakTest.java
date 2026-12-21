package com.company.fas.mcp.common;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.PatternLayout;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.company.fas.mcp.application.ApplicationConfig;
import com.company.fas.mcp.common.util.SecretMasker;
import com.company.fas.mcp.config.ConfigLoader;
import com.company.fas.mcp.config.ConfigValidator;
import com.company.fas.mcp.config.ResolvedConfig;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.testutil.MockAtlassianServer;
import com.company.fas.mcp.testutil.TestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that the PAT never appears in logs, error messages or tool output.
 */
class SecretLeakTest {

    private static final String PAT = "jira-pat-must-never-leak-1234567890";

    private MockAtlassianServer server;
    private ListAppender<ILoggingEvent> appender;
    private Logger rootLogger;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() throws Exception {
        SecretMasker.clear();
        server = new MockAtlassianServer();
        rootLogger = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        appender = new ListAppender<>();
        appender.start();
        rootLogger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        rootLogger.detachAppender(appender);
        SecretMasker.clear();
        server.close();
    }

    private ApplicationConfig config() throws Exception {
        Path file = tempDir.resolve("application.yml");
        Files.writeString(file, """
                jira:
                  enabled: true
                  base-url: %s
                  api-version: v2
                  pat: ${JIRA_PAT}
                confluence:
                  enabled: false
                """.formatted(server.baseUrl()));
        ConfigLoader.LoadResult loaded = ConfigLoader.load(file, Map.of("JIRA_PAT", PAT), Map.of());
        ResolvedConfig resolved = ConfigValidator.validate(loaded.properties(), loaded.unresolvedPlaceholders());
        ApplicationConfig applicationConfig = new ApplicationConfig(resolved);
        applicationConfig.registerSecretsForMasking();
        applicationConfig.initialize();
        return applicationConfig;
    }

    @Test
    void patIsNotPresentInAnyLogEvent() throws Exception {
        server.respond("/rest/api/2/search", 401, "{\"errorMessages\":[\"Unauthorized\"]}");
        ApplicationConfig applicationConfig = config();

        McpTool tool = applicationConfig.toolRegistry().find("search_issues");
        var exception = assertThrows(com.company.fas.mcp.common.exception.FasMcpException.class,
                () -> tool.call(Map.of("jql", "project = DEMO")));

        assertFalse(exception.getMessage().contains(PAT), exception.getMessage());
        assertFalse(appender.list.isEmpty(), "Expected log events");

        PatternLayout layout = new PatternLayout();
        layout.setContext(rootLogger.getLoggerContext());
        layout.setPattern("%level %logger - %maskedMsg");
        layout.start();

        for (ILoggingEvent event : appender.list) {
            assertFalse(event.getFormattedMessage().contains(PAT), "Raw log leaked PAT: " + event.getFormattedMessage());
            String formatted = layout.doLayout(event);
            assertFalse(formatted.contains(PAT), "Formatted log leaked PAT: " + formatted);
        }
    }

    @Test
    void patIsNotPresentInSuccessfulLogs() throws Exception {
        server.respond("/rest/api/2/search", 200, TestSupport.fixture("jira/search-response.json"));
        ApplicationConfig applicationConfig = config();

        McpTool tool = applicationConfig.toolRegistry().find("search_issues");
        tool.call(Map.of("jql", "project = DEMO"));

        for (ILoggingEvent event : appender.list) {
            assertFalse(event.getFormattedMessage().contains(PAT), "Log leaked PAT: " + event.getFormattedMessage());
        }
    }

    @Test
    void patIsNotPresentInConfigToString() throws Exception {
        ApplicationConfig applicationConfig = config();
        ResolvedConfig resolved = applicationConfig.config();

        assertFalse(resolved.jira().orElseThrow().toString().contains(PAT));
        assertTrue(resolved.jira().orElseThrow().toString().contains("****"));
        assertFalse(resolved.toString().contains(PAT));
    }

    @Test
    void bearerHeaderIsMaskedByConverter() {
        SecretMasker.register(PAT);
        String masked = SecretMasker.mask("Authorization: Bearer " + PAT);
        assertFalse(masked.contains(PAT), masked);
        assertTrue(masked.contains("Bearer ****"), masked);
    }
}
