package com.company.fas.mcp.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigLoaderTest {

    @TempDir
    Path tempDir;

    private Path write(String content) throws IOException {
        Path file = tempDir.resolve("application.yml");
        Files.writeString(file, content);
        return file;
    }

    @Test
    void loadsYamlAndResolvesPlaceholders() throws IOException {
        Path file = write("""
                server:
                  name: test-server
                  version: 9.9.9
                jira:
                  enabled: true
                  base-url: https://jira.example.local
                  api-version: v2
                  pat: ${JIRA_PAT}
                  timeout: 15s
                confluence:
                  enabled: false
                logging:
                  level: debug
                """);

        ConfigLoader.LoadResult result = ConfigLoader.load(file, Map.of("JIRA_PAT", "secret-value"), Map.of());

        assertEquals("test-server", result.properties().server().name());
        assertEquals("secret-value", result.properties().jira().pat());
        assertEquals("15s", result.properties().jira().timeout());
        assertFalse(result.properties().confluence().enabledOrDefault());
        assertTrue(result.unresolvedPlaceholders().isEmpty());
    }

    @Test
    void reportsUnresolvedPlaceholders() throws IOException {
        Path file = write("""
                jira:
                  enabled: true
                  base-url: https://jira.example.local
                  pat: ${MISSING_JIRA_PAT}
                """);

        ConfigLoader.LoadResult result = ConfigLoader.load(file, Map.of(), Map.of());

        assertEquals("MISSING_JIRA_PAT", result.unresolvedPlaceholders().get("jira.pat"));
        assertEquals("", result.properties().jira().pat());
    }

    @Test
    void supportsDefaultPlaceholderValues() throws IOException {
        Path file = write("""
                jira:
                  enabled: true
                  base-url: ${JIRA_URL:-https://jira.default.local}
                  pat: ${JIRA_PAT:-fallback-token}
                """);

        ConfigLoader.LoadResult result = ConfigLoader.load(file, Map.of(), Map.of());

        assertEquals("https://jira.default.local", result.properties().jira().baseUrl());
        assertEquals("fallback-token", result.properties().jira().pat());
    }

    @Test
    void appliesEnvironmentOverrides() throws IOException {
        Path file = write("""
                jira:
                  enabled: true
                  base-url: https://jira.example.local
                  pat: ${JIRA_PAT}
                """);

        ConfigLoader.LoadResult result = ConfigLoader.load(file,
                Map.of("JIRA_PAT", "env-token",
                        "FAS_MCP_JIRA_BASE_URL", "https://jira.override.local",
                        "FAS_MCP_LIMITS_MAX_PAGE_SIZE", "77"),
                Map.of());

        assertEquals("https://jira.override.local", result.properties().jira().baseUrl());
        assertEquals(77, result.properties().limits().maxPageSize());
    }

    @Test
    void legacyEnvironmentNamesStillWork() throws IOException {
        Path file = write("""
                jira:
                  enabled: true
                  base-url: https://jira.example.local
                  pat: ${JIRA_PAT}
                """);

        ConfigLoader.LoadResult result = ConfigLoader.load(file,
                Map.of("JIRA_PAT", "env-token",
                        "ATLASSIAN_MCP_JIRA_BASE_URL", "https://jira.legacy.local"),
                Map.of());

        assertEquals("https://jira.legacy.local", result.properties().jira().baseUrl());
    }

    @Test
    void rejectsUnknownParameter() throws IOException {
        Path file = write("""
                jira:
                  enabled: true
                  base-url: https://jira.example.local
                  unknown-parameter: value
                """);

        ConfigException exception = assertThrows(ConfigException.class,
                () -> ConfigLoader.load(file, Map.of(), Map.of()));
        assertTrue(exception.getMessage().contains("unknown-parameter"), exception.getMessage());
    }

    @Test
    void rejectsMissingFile() {
        Path missing = tempDir.resolve("absent.yml");
        ConfigException exception = assertThrows(ConfigException.class,
                () -> ConfigLoader.load(missing, Map.of(), Map.of()));
        assertTrue(exception.getMessage().contains("не найден"), exception.getMessage());
    }

    @Test
    void resolvesConfigPathFromEnvironment() throws IOException {
        Path file = write("jira:\n  enabled: false\n");
        Path resolved = ConfigLoader.resolveConfigPath(null, Map.of("FAS_MCP_CONFIG", file.toString()), Map.of());
        assertEquals(file, resolved);
    }

    @Test
    void rejectsBrokenYaml() throws IOException {
        Path file = write("jira:\n  enabled: [unclosed\n");
        assertThrows(ConfigException.class, () -> ConfigLoader.load(file, Map.of(), Map.of()));
    }

    @Test
    void findConfigFileReturnsExplicitPathEvenIfMissing() {
        Path missing = tempDir.resolve("absent.yml");
        assertEquals(Optional.of(missing), ConfigLoader.findConfigFile(missing));
    }
}
