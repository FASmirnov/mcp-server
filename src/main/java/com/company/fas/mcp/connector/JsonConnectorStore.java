package com.company.fas.mcp.connector;

import com.company.fas.mcp.common.util.DurationParser;
import com.company.fas.mcp.common.util.Json;
import com.company.fas.mcp.config.ConfigException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.List;

/**
 * JSON backed {@link ConnectorStore}. The file contains only non-secret settings;
 * secrets live in {@link CredentialStore}.
 */
public final class JsonConnectorStore implements ConnectorStore {

    private static final ObjectMapper MAPPER = Json.MAPPER;
    private static final int VERSION = 1;

    private final Path path;

    public JsonConnectorStore() {
        this(defaultPath());
    }

    public JsonConnectorStore(Path path) {
        this.path = path;
    }

    public static Path defaultPath() {
        String override = System.getProperty("fas.mcp.desktop.config");
        if (override == null || override.isBlank()) {
            override = System.getProperty("atlassian.mcp.desktop.config");
        }
        if (override == null || override.isBlank()) {
            override = System.getenv("FAS_MCP_DESKTOP_CONFIG");
        }
        if (override == null || override.isBlank()) {
            override = System.getenv("ATLASSIAN_MCP_DESKTOP_CONFIG");
        }
        if (override != null && !override.isBlank()) {
            return Path.of(override);
        }
        return Path.of(System.getProperty("user.home"), ".fas-mcp", "connectors.json");
    }

    @Override
    public List<ConnectorInstance> load() {
        if (!Files.isRegularFile(path)) {
            return List.of();
        }
        try {
            String text = Files.readString(path);
            if (text.isBlank()) {
                return List.of();
            }
            ConnectorDocument document = MAPPER.readValue(text, ConnectorDocument.class);
            if (document == null || document.connectors() == null) {
                return List.of();
            }
            return document.connectors().stream().map(this::toInstance).toList();
        } catch (IOException e) {
            throw new ConfigException("Не удалось прочитать конфигурацию коннекторов: " + path, e);
        }
    }

    @Override
    public void save(List<ConnectorInstance> instances) {
        ConnectorDocument document = new ConnectorDocument(VERSION,
                instances == null ? List.of() : instances.stream().map(this::toStored).toList());
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path temp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(temp, MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(document));
            move(temp, path);
        } catch (IOException e) {
            throw new ConfigException("Не удалось сохранить конфигурацию коннекторов: " + path, e);
        }
    }

    private void move(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private StoredConnector toStored(ConnectorInstance instance) {
        return new StoredConnector(
                instance.id(),
                instance.type(),
                instance.displayName(),
                instance.enabled(),
                instance.baseUrl() == null ? "" : instance.baseUrl().toString(),
                instance.deployment(),
                instance.apiVersion(),
                formatTimeout(instance.timeout()),
                instance.authMethod() == null ? null : instance.authMethod().name(),
                instance.username(),
                instance.secretRef(),
                instance.sslVerify(),
                instance.readOnly());
    }

    private ConnectorInstance toInstance(StoredConnector stored) {
        try {
            URI baseUrl = stored.baseUrl() == null || stored.baseUrl().isBlank()
                    ? null
                    : URI.create(stored.baseUrl().trim());
            Duration timeout = DurationParser.parse(stored.timeout(), Duration.ofSeconds(30));
            AuthMethod authMethod = stored.authMethod() == null || stored.authMethod().isBlank()
                    ? AuthMethod.PAT
                    : AuthMethod.valueOf(stored.authMethod().trim().toUpperCase(java.util.Locale.ROOT));
            String secretRef = stored.secretRef() == null || stored.secretRef().isBlank()
                    ? stored.id()
                    : stored.secretRef();
            String deployment = stored.deployment() == null || stored.deployment().isBlank()
                    ? "datacenter"
                    : stored.deployment().trim();
            return new ConnectorInstance(stored.id(), stored.type(), stored.displayName(), stored.enabled(),
                    baseUrl, deployment, stored.apiVersion(), timeout, authMethod, stored.username(), secretRef,
                    stored.sslVerify() == null || stored.sslVerify(),
                    stored.readOnly() == null || stored.readOnly());
        } catch (RuntimeException e) {
            throw new ConfigException("Некорректная запись коннектора '" + stored.id() + "' в " + path + ": " + e.getMessage(), e);
        }
    }

    private static String formatTimeout(Duration timeout) {
        if (timeout == null) {
            return "30s";
        }
        if (timeout.toMillis() % 1000 == 0) {
            return timeout.getSeconds() + "s";
        }
        return timeout.toMillis() + "ms";
    }

    public record ConnectorDocument(int version, List<StoredConnector> connectors) {
    }

    public record StoredConnector(
            String id,
            String type,
            String displayName,
            boolean enabled,
            String baseUrl,
            String deployment,
            String apiVersion,
            String timeout,
            String authMethod,
            String username,
            String secretRef,
            Boolean sslVerify,
            Boolean readOnly) {
    }
}
