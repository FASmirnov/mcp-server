package com.company.fas.mcp.connector;

import com.company.fas.mcp.common.auth.SecretString;
import com.company.fas.mcp.common.http.HttpSettings;
import com.company.fas.mcp.config.ConfigException;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.PrefixedMcpTool;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Runtime registry of desktop connectors. Loads persisted instances, creates runtimes for enabled
 * connectors and exposes their MCP tools. Secrets are read from {@link CredentialStore} only when
 * a runtime is created.
 */
public final class ConnectorManager {

    private final List<ConnectorFactory> factories;
    private final Map<String, ConnectorFactory> factoriesById = new LinkedHashMap<>();
    private final List<ConnectorDescriptor> descriptors = new ArrayList<>();
    private final ConnectorStore store;
    private final CredentialStore credentials;
    private final HttpSettings http;
    private final Limits limits;
    private final String userAgent;

    private List<ConnectorInstance> instances = List.of();
    private final Map<String, ConnectorRuntime> runtimes = new LinkedHashMap<>();
    private final Map<String, String> errors = new LinkedHashMap<>();

    public ConnectorManager(Collection<ConnectorFactory> factories,
                            Collection<ConnectorDescriptor> additionalDescriptors,
                            ConnectorStore store,
                            CredentialStore credentials,
                            HttpSettings http,
                            Limits limits,
                            String userAgent) {
        this.factories = factories == null ? List.of() : List.copyOf(factories);
        for (ConnectorFactory factory : this.factories) {
            factoriesById.put(factory.descriptor().id(), factory);
            descriptors.add(factory.descriptor());
        }
        if (additionalDescriptors != null) {
            descriptors.addAll(additionalDescriptors);
        }
        this.store = store;
        this.credentials = credentials;
        this.http = http;
        this.limits = limits;
        this.userAgent = userAgent;
        refresh();
    }

    public List<ConnectorDescriptor> descriptors() {
        return List.copyOf(descriptors);
    }

    public Optional<ConnectorDescriptor> descriptor(String id) {
        return descriptors.stream().filter(d -> d.id().equals(id)).findFirst();
    }

    public void validate(ConnectorInstance instance) {
        ConnectorInstance normalized = normalize(instance);
        requireFactory(normalized.type()).validate(normalized);
    }

    public synchronized List<ConnectorInstance> instances() {
        return List.copyOf(instances);
    }

    public synchronized Map<String, String> errors() {
        return Map.copyOf(errors);
    }

    public synchronized Optional<ConnectorRuntime> runtime(String instanceId) {
        return Optional.ofNullable(runtimes.get(instanceId));
    }

    public synchronized List<McpTool> toolsFor(String instanceId) {
        ConnectorRuntime runtime = runtimes.get(instanceId);
        return runtime == null ? List.of() : runtime.tools();
    }

    public synchronized List<McpTool> allTools() {
        List<McpTool> result = new ArrayList<>();
        for (ConnectorRuntime runtime : runtimes.values()) {
            result.addAll(runtime.tools());
        }
        return List.copyOf(result);
    }

    /**
     * MCP tools for all enabled connector instances, renamed to be unique across
     * instances ({@code <instance-id>_<tool-name>}).
     */
    public synchronized List<McpTool> mcpTools() {
        List<McpTool> result = new ArrayList<>();
        for (ConnectorRuntime runtime : runtimes.values()) {
            String prefix = toolPrefix(runtime.instance());
            for (McpTool tool : runtime.tools()) {
                result.add(new PrefixedMcpTool(prefix, runtime.instance().displayName(), tool));
            }
        }
        return List.copyOf(result);
    }

    private static String toolPrefix(ConnectorInstance instance) {
        String id = instance.id() == null || instance.id().isBlank() ? "connector" : instance.id();
        return id.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_");
    }

    public String newId(String type) {
        String prefix = type == null || type.isBlank() ? "connector" : type.trim().toLowerCase(java.util.Locale.ROOT);
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    public synchronized ConnectorInstance save(ConnectorInstance instance, CredentialMaterial material) {
        ConnectorInstance normalized = normalize(instance);
        ConnectorFactory factory = requireFactory(normalized.type());
        factory.validate(normalized);

        SecretString newSecret = material != null && material.hasSecret() ? material.secret() : null;
        if (normalized.enabled() && newSecret == null && credentials.load(normalized.secretRef()).isEmpty()) {
            throw new ConfigException("Для включённого коннектора необходимо сохранить токен или пароль.");
        }
        if (newSecret != null) {
            credentials.save(normalized.secretRef(), newSecret);
        }

        List<ConnectorInstance> updated = new ArrayList<>(instances);
        int index = indexOf(updated, normalized.id());
        if (index >= 0) {
            updated.set(index, normalized);
        } else {
            updated.add(normalized);
        }
        store.save(updated);
        instances = List.copyOf(updated);
        refreshRuntimes();
        return normalized;
    }

    public synchronized void delete(String instanceId) {
        List<ConnectorInstance> updated = new ArrayList<>(instances);
        int index = indexOf(updated, instanceId);
        if (index < 0) {
            return;
        }
        ConnectorInstance removed = updated.remove(index);
        if (removed.secretRef() != null && !removed.secretRef().isBlank()) {
            credentials.delete(removed.secretRef());
        }
        store.save(updated);
        instances = List.copyOf(updated);
        refreshRuntimes();
    }

    public synchronized void setEnabled(String instanceId, boolean enabled) {
        int index = indexOf(instances, instanceId);
        if (index < 0) {
            throw new ConfigException("Коннектор не найден: " + instanceId);
        }
        ConnectorInstance current = instances.get(index);
        ConnectorInstance updated = current.withEnabled(enabled);
        if (enabled && credentials.load(updated.secretRef()).isEmpty()) {
            throw new ConfigException("Нельзя включить коннектор без сохранённого секрета.");
        }
        List<ConnectorInstance> all = new ArrayList<>(instances);
        all.set(index, updated);
        store.save(all);
        instances = List.copyOf(all);
        refreshRuntimes();
    }

    /**
     * Enables or disables all connectors at once. When enabling, instances without a
     * stored secret are skipped (they would fail to create a runtime anyway).
     */
    public synchronized void setAllEnabled(boolean enabled) {
        List<ConnectorInstance> updated = new ArrayList<>(instances);
        boolean changed = false;
        for (int i = 0; i < updated.size(); i++) {
            ConnectorInstance current = updated.get(i);
            if (current.enabled() == enabled) {
                continue;
            }
            if (enabled && credentials.load(current.secretRef()).isEmpty()) {
                continue;
            }
            updated.set(i, current.withEnabled(enabled));
            changed = true;
        }
        if (!changed) {
            return;
        }
        store.save(updated);
        instances = List.copyOf(updated);
        refreshRuntimes();
    }

    /**
     * Tests connectivity without persisting anything. For an existing instance pass
     * {@code material == null} to use the stored secret.
     */
    public String testConnection(ConnectorInstance instance, CredentialMaterial material) {
        ConnectorInstance normalized = normalize(instance);
        ConnectorFactory factory = requireFactory(normalized.type());
        factory.validate(normalized);
        CredentialMaterial effective = material != null && material.hasSecret()
                ? withUsername(material, normalized)
                : loadCredential(normalized);
        ConnectorRuntime runtime = factory.create(normalized, effective, http, limits, userAgent);
        try {
            return runtime.healthCheck();
        } finally {
            try {
                runtime.close();
            } catch (Exception ignored) {
                // best effort shutdown
            }
        }
    }

    public synchronized void refresh() {
        instances = List.copyOf(store.load());
        refreshRuntimes();
    }

    /**
     * Closes all active runtimes (HTTP clients) and forgets them. Called on application exit.
     */
    public synchronized void close() {
        closeRuntimes();
        runtimes.clear();
        errors.clear();
    }

    private void closeRuntimes() {
        for (ConnectorRuntime runtime : runtimes.values()) {
            try {
                runtime.close();
            } catch (Exception ignored) {
                // best effort shutdown
            }
        }
    }

    private void refreshRuntimes() {
        closeRuntimes();
        runtimes.clear();
        errors.clear();
        for (ConnectorInstance instance : instances) {
            if (!instance.enabled()) {
                continue;
            }
            try {
                ConnectorFactory factory = requireFactory(instance.type());
                factory.validate(instance);
                CredentialMaterial credential = loadCredential(instance);
                runtimes.put(instance.id(), factory.create(instance, credential, http, limits, userAgent));
            } catch (Exception e) {
                errors.put(instance.id(), message(e));
            }
        }
    }

    private CredentialMaterial loadCredential(ConnectorInstance instance) {
        return credentials.load(instance.secretRef())
                .map(secret -> new CredentialMaterial(instance.username(), secret))
                .orElseThrow(() -> new ConfigException("Секрет коннектора не найден в хранилище."));
    }

    private ConnectorFactory requireFactory(String type) {
        ConnectorFactory factory = factoriesById.get(type);
        if (factory == null) {
            throw new ConfigException("Неизвестный тип коннектора: " + type);
        }
        return factory;
    }

    private ConnectorInstance normalize(ConnectorInstance instance) {
        if (instance == null) {
            throw new ConfigException("Connector instance must not be null");
        }
        ConnectorDescriptor descriptor = descriptors.stream()
                .filter(d -> d.id().equals(instance.type()))
                .findFirst()
                .orElse(null);
        String apiVersion = instance.apiVersion() == null || instance.apiVersion().isBlank()
                ? descriptor != null ? descriptor.defaultApiVersion() : ""
                : instance.apiVersion().trim();
        Duration timeout = instance.timeout() == null ? Duration.ofSeconds(30) : instance.timeout();
        String secretRef = instance.secretRef() == null || instance.secretRef().isBlank()
                ? instance.id()
                : instance.secretRef();
        return new ConnectorInstance(
                instance.id() == null ? "" : instance.id().trim(),
                instance.type() == null ? "" : instance.type().trim(),
                instance.displayName() == null ? "" : instance.displayName().trim(),
                instance.enabled(),
                instance.baseUrl(),
                normalizeDeployment(instance.deployment(), descriptor),
                apiVersion,
                timeout,
                instance.authMethod(),
                instance.username() == null ? null : instance.username().trim(),
                secretRef,
                instance.sslVerify(),
                instance.readOnly());
    }

    private static String normalizeDeployment(String deployment, ConnectorDescriptor descriptor) {
        if (deployment != null && !deployment.isBlank()) {
            return deployment.trim();
        }
        return descriptor != null && !descriptor.deployments().isEmpty()
                ? descriptor.deployments().get(0)
                : "datacenter";
    }

    private static CredentialMaterial withUsername(CredentialMaterial material, ConnectorInstance instance) {
        if (material.username() != null && !material.username().isBlank()) {
            return material;
        }
        return new CredentialMaterial(instance.username(), material.secret());
    }

    private static int indexOf(List<ConnectorInstance> instances, String id) {
        for (int i = 0; i < instances.size(); i++) {
            if (instances.get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private static String message(Exception e) {
        if (e instanceof com.company.fas.mcp.common.exception.FasMcpException atl) {
            return atl.toAgentMessage();
        }
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }
}
