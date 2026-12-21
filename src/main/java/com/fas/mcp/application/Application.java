package com.company.fas.mcp.application;

import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.util.SecretMasker;
import com.company.fas.mcp.config.ConfigException;
import com.company.fas.mcp.config.ConfigLoader;
import com.company.fas.mcp.config.ConfigValidator;
import com.company.fas.mcp.config.ResolvedConfig;
import com.company.fas.mcp.connector.ConnectorManager;
import com.company.fas.mcp.desktop.DesktopConnectors;
import com.company.fas.mcp.mcp.McpServerFactory;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.desktop.DesktopApplication;
import com.company.fas.mcp.desktop.DesktopMode;
import io.modelcontextprotocol.server.McpSyncServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Entry point of the FAS-Mcp server.
 *
 * <p>Usage: {@code fas-mcp [--config <path>]}. All diagnostics go to STDERR.
 */
public final class Application {

    private static final Logger log = LoggerFactory.getLogger(Application.class);

    private Application() {
    }

    public static void main(String[] args) {
        if (DesktopMode.isRequested(args)) {
            DesktopApplication.launch(args);
            return;
        }
        int exitCode = run(args);
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }

    static int run(String[] args) {
        Path configPath = parseConfigArgument(args);
        boolean configRequested = ConfigLoader.findConfigFile(configPath).isPresent();
        RuntimeException desktopConfigError = null;
        boolean desktopEnabled = false;
        ResolvedConfig config;
        try {
            try {
                desktopEnabled = DesktopConnectors.hasEnabledConnectors();
            } catch (RuntimeException e) {
                if (!configRequested) {
                    throw e;
                }
                desktopConfigError = e;
            }

            if (configRequested) {
                ConfigLoader.LoadResult loaded = ConfigLoader.load(configPath);
                config = ConfigValidator.validate(loaded.properties(), loaded.unresolvedPlaceholders(), desktopEnabled);
            } else if (desktopEnabled) {
                config = DesktopConnectors.defaultResolvedConfig();
            } else {
                // Preserve the original "configuration file not found" error.
                ConfigLoader.load(configPath);
                throw new ConfigException("unreachable");
            }
        } catch (ConfigException e) {
            // Logging is not configured yet: write the configuration error to STDERR directly.
            System.err.println("[fas-mcp] ОШИБКА КОНФИГУРАЦИИ:");
            System.err.println(e.getMessage());
            return 2;
        } catch (RuntimeException e) {
            System.err.println("[fas-mcp] Не удалось загрузить конфигурацию: " + e.getMessage());
            return 2;
        }

        LoggingSupport.configure(config.logging());

        ApplicationConfig applicationConfig = new ApplicationConfig(config);
        applicationConfig.registerSecretsForMasking();

        log.info("Starting {} {}", applicationConfig.serverName(), applicationConfig.serverVersion());
        log.info("Configuration loaded. Jira: {}, Confluence: {}",
                config.jira().map(j -> "enabled (" + j.baseUrl() + ")").orElse("disabled"),
                config.confluence().map(c -> "enabled (" + c.baseUrl() + ")").orElse("disabled"));

        try {
            applicationConfig.initialize();
        } catch (FasMcpException e) {
            log.error("Не удалось инициализировать модули: {}", e.toAgentMessage());
            return 3;
        } catch (RuntimeException e) {
            log.error("Не удалось инициализировать модули", e);
            return 3;
        }

        ConnectorManager desktopManager = registerDesktopConnectors(config, applicationConfig, desktopConfigError);

        com.company.fas.mcp.mcp.McpServerFactory.Handle handle;
        try {
            handle = com.company.fas.mcp.mcp.McpServerFactory.create(applicationConfig);
        } catch (RuntimeException e) {
            log.error("Не удалось запустить MCP-сервер", e);
            return 4;
        }
        McpSyncServer server = handle.server();

        CountDownLatch shutdown = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("Shutting down MCP server");
            try {
                server.closeGracefully();
            } catch (RuntimeException e) {
                log.debug("Graceful shutdown failed: {}", e.getMessage());
            }
            if (desktopManager != null) {
                desktopManager.close();
            }
            shutdown.countDown();
        }, "fas-mcp-shutdown"));

        log.info("FAS-Mcp server is ready (STDIO)");
        try {
            // Block the main thread until the client closes STDIN or the JVM is asked to stop.
            while (!shutdown.await(500, TimeUnit.MILLISECONDS)) {
                if (handle.closed().await(0, TimeUnit.MILLISECONDS)) {
                    log.info("STDIN closed by MCP client, shutting down");
                    server.closeGracefully();
                    if (desktopManager != null) {
                        desktopManager.close();
                    }
                    break;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return 0;
    }

    private static ConnectorManager registerDesktopConnectors(ResolvedConfig config, ApplicationConfig applicationConfig,
                                                  RuntimeException desktopConfigError) {
        if (desktopConfigError != null) {
            log.warn("Desktop connectors were not loaded: {}", desktopConfigError.getMessage());
            return null;
        }
        try {
            ConnectorManager manager = DesktopConnectors.createManager(
                    config.http(), config.limits(), applicationConfig.serverName() + "/" + applicationConfig.serverVersion());
            List<McpTool> tools = manager.mcpTools();
            int added = 0;
            for (McpTool tool : tools) {
                if (tool.name() == null || !tool.name().matches("[a-zA-Z0-9_-]{1,128}")) {
                    log.warn("Skipping desktop tool with invalid MCP name: {}", tool.name());
                    continue;
                }
                if (applicationConfig.toolRegistry().find(tool.name()) != null) {
                    log.warn("Skipping desktop tool '{}' because the name is already registered", tool.name());
                    continue;
                }
                applicationConfig.toolRegistry().register(tool);
                added++;
            }
            if (added > 0) {
                log.info("Desktop connectors registered: {} tool(s)", added);
            }
            if (!manager.errors().isEmpty()) {
                log.warn("Desktop connectors with errors: {}", manager.errors());
            }
            applicationConfig.toolRegistry().validateToolNames();
            return manager;
        } catch (RuntimeException e) {
            log.warn("Desktop connectors were not loaded: {}", e.getMessage());
            return null;
        }
    }

    static Path parseConfigArgument(String[] args) {
        if (args == null) {
            return null;
        }
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if ("--config".equals(arg) || "-c".equals(arg)) {
                if (i + 1 >= args.length) {
                    throw new ConfigException("Параметр --config требует путь к файлу конфигурации");
                }
                return Path.of(args[i + 1]);
            }
            if (arg.startsWith("--config=")) {
                return Path.of(arg.substring("--config=".length()));
            }
            if ("--help".equals(arg) || "-h".equals(arg)) {
                System.err.println("FAS-Mcp (read-only MCP server)");
                System.err.println("Usage: fas-mcp [--config <path-to-application.yml>]");
                System.err.println("Configuration can also be set via FAS_MCP_CONFIG environment variable.");
                System.exit(0);
            }
        }
        return null;
    }

    /**
     * Applies the configured log level and optional log file.
     */
    static final class LoggingSupport {

        private LoggingSupport() {
        }

        static void configure(com.company.fas.mcp.config.LoggingConfig logging) {
            if (!(org.slf4j.LoggerFactory.getILoggerFactory() instanceof ch.qos.logback.classic.LoggerContext context)) {
                return;
            }
            ch.qos.logback.classic.Logger root = context.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
            root.setLevel(ch.qos.logback.classic.Level.toLevel(logging.level(), ch.qos.logback.classic.Level.INFO));

            if (logging.maskSecrets()) {
                log.info("Secret masking is enabled");
            }

            String file = logging.file();
            if (file != null && !file.isBlank()) {
                try {
                    ch.qos.logback.classic.encoder.PatternLayoutEncoder encoder =
                            new ch.qos.logback.classic.encoder.PatternLayoutEncoder();
                    encoder.setContext(context);
                    encoder.setPattern("%d{yyyy-MM-dd HH:mm:ss.SSS} %-5level [%thread] %logger{36} - %maskedMsg%n");
                    encoder.start();

                    ch.qos.logback.core.FileAppender<ch.qos.logback.classic.spi.ILoggingEvent> appender =
                            new ch.qos.logback.core.FileAppender<>();
                    appender.setContext(context);
                    appender.setName("FILE");
                    appender.setFile(file);
                    appender.setEncoder(encoder);
                    appender.setAppend(true);
                    appender.start();

                    root.addAppender(appender);
                    log.info("Log file enabled: {}", file);
                } catch (RuntimeException e) {
                    log.warn("Не удалось включить файловый лог '{}': {}", file, e.getMessage());
                }
            }
        }
    }
}
