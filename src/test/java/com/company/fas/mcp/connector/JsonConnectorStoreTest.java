package com.company.fas.mcp.connector;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonConnectorStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void roundTripsNonSecretConnectorSettings() throws Exception {
        Path file = tempDir.resolve("connectors.json");
        JsonConnectorStore store = new JsonConnectorStore(file);
        ConnectorInstance instance = new ConnectorInstance(
                "jira-1",
                "jira",
                "Jira prod",
                true,
                URI.create("https://jira.example.local"),
                "datacenter",
                "auto",
                Duration.ofSeconds(45),
                AuthMethod.PAT,
                null,
                "jira-1",
                false,
                true);

        store.save(List.of(instance));

        List<ConnectorInstance> loaded = store.load();
        assertEquals(1, loaded.size());
        ConnectorInstance actual = loaded.get(0);
        assertEquals(instance.id(), actual.id());
        assertEquals(instance.type(), actual.type());
        assertEquals(instance.displayName(), actual.displayName());
        assertTrue(actual.enabled());
        assertEquals(instance.baseUrl(), actual.baseUrl());
        assertEquals(instance.apiVersion(), actual.apiVersion());
        assertEquals(Duration.ofSeconds(45), actual.timeout());
        assertEquals(AuthMethod.PAT, actual.authMethod());
        assertEquals(instance.secretRef(), actual.secretRef());
        assertFalse(actual.sslVerify());
        assertTrue(actual.readOnly());

        String json = java.nio.file.Files.readString(file);
        assertFalse(json.contains("secretValue"));
        assertFalse(json.contains("password"));
        assertFalse(json.contains("token"));
    }

    @Test
    void returnsEmptyListWhenFileIsMissing() {
        JsonConnectorStore store = new JsonConnectorStore(tempDir.resolve("missing.json"));
        assertTrue(store.load().isEmpty());
    }
}
