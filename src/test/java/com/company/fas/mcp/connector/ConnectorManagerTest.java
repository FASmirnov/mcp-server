package com.company.fas.mcp.connector;

import com.company.fas.mcp.common.auth.SecretString;
import com.company.fas.mcp.common.http.HttpSettings;
import com.company.fas.mcp.common.http.ProxySettings;
import com.company.fas.mcp.common.http.SslSettings;
import com.company.fas.mcp.config.ConfigException;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolSchema;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConnectorManagerTest {

    @TempDir
    Path tempDir;

    @Test
    void savesEnabledConnectorAndExposesTools() {
        ConnectorManager manager = manager();
        ConnectorInstance instance = instance("fake-1", true);

        ConnectorInstance saved = manager.save(instance, CredentialMaterial.pat(SecretString.of("token")));

        assertEquals("fake-1", saved.id());
        assertEquals(1, manager.instances().size());
        assertEquals(1, manager.allTools().size());
        assertEquals("fake_tool", manager.allTools().get(0).name());
        assertTrue(manager.runtime("fake-1").isPresent());
    }

    @Test
    void disabledConnectorHasNoRuntimeUntilEnabled() {
        ConnectorManager manager = manager();
        manager.save(instance("fake-1", false), null);
        assertTrue(manager.allTools().isEmpty());
        assertTrue(manager.runtime("fake-1").isEmpty());

        manager.save(instance("fake-1", true), CredentialMaterial.pat(SecretString.of("token")));
        assertEquals(1, manager.allTools().size());
    }

    @Test
    void enablingWithoutStoredSecretFails() {
        ConnectorManager manager = manager();
        manager.save(instance("fake-1", false), null);

        assertThrows(ConfigException.class, () -> manager.setEnabled("fake-1", true));
    }

    @Test
    void deleteRemovesInstanceAndSecret() {
        ConnectorManager manager = manager();
        manager.save(instance("fake-1", true), CredentialMaterial.pat(SecretString.of("token")));

        manager.delete("fake-1");

        assertTrue(manager.instances().isEmpty());
        assertTrue(manager.allTools().isEmpty());
        assertTrue(credentials.load("fake-1").isEmpty());
    }

    @Test
    void mcpToolsArePrefixedPerInstance() {
        ConnectorManager manager = manager();
        manager.save(instance("fake-1", true), CredentialMaterial.pat(SecretString.of("token")));

        List<McpTool> tools = manager.mcpTools();

        assertEquals(1, tools.size());
        assertEquals("fake_1_fake_tool", tools.get(0).name());
        assertTrue(tools.get(0).description().contains("Fake"));
    }

    private ConnectorManager manager() {
        JsonConnectorStore store = new JsonConnectorStore(tempDir.resolve("connectors.json"));
        InMemoryCredentialStore credentials = new InMemoryCredentialStore();
        this.credentials = credentials;
        HttpSettings http = new HttpSettings(Duration.ofSeconds(1), Duration.ofSeconds(1), 1024, 0,
                Duration.ofSeconds(1), ProxySettings.disabled(), SslSettings.none());
        Limits limits = new Limits(10, 50, 1024, 1000, 1, 10, 0, Duration.ofSeconds(1));
        return new ConnectorManager(List.of(new FakeConnectorFactory()), List.of(), store, credentials, http, limits, "test");
    }

    private InMemoryCredentialStore credentials;

    private static ConnectorInstance instance(String id, boolean enabled) {
        return new ConnectorInstance(id, "fake", "Fake", enabled, URI.create("https://fake.example"),
                "datacenter", "v1", Duration.ofSeconds(5), AuthMethod.PAT, null, id, true, true);
    }

    private static final class FakeConnectorFactory implements ConnectorFactory {

        private final ConnectorDescriptor descriptor = new ConnectorDescriptor(
                "fake", "Fake", "Fake connector", true, List.of(AuthMethod.PAT), List.of("v1"), "v1");

        @Override
        public ConnectorDescriptor descriptor() {
            return descriptor;
        }

        @Override
        public void validate(ConnectorInstance instance) {
            ConnectorValidation.validateBase(instance, Set.of("v1"), Set.of(AuthMethod.PAT), Duration.ofSeconds(5));
        }

        @Override
        public ConnectorRuntime create(ConnectorInstance instance, CredentialMaterial credentials,
                                       HttpSettings http, Limits limits, String userAgent) {
            return new ConnectorRuntime() {
                @Override
                public ConnectorInstance instance() {
                    return instance;
                }

                @Override
                public List<McpTool> tools() {
                    return List.of(new FakeTool());
                }

                @Override
                public String healthCheck() {
                    return "OK: Fake";
                }
            };
        }
    }

    private static final class FakeTool implements McpTool {

        @Override
        public String name() {
            return "fake_tool";
        }

        @Override
        public String description() {
            return "Fake tool";
        }

        @Override
        public Map<String, Object> inputSchema() {
            return ToolSchema.object().build();
        }

        @Override
        public Object call(Map<String, Object> arguments) {
            return Map.of("ok", true);
        }
    }
}
