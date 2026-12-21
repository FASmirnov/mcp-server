package com.company.fas.mcp.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigValidatorTest {

    @TempDir
    Path tempDir;

    private static ServerProperties props(ServerProperties.JiraSection jira, ServerProperties.ConfluenceSection confluence) {
        return new ServerProperties(null, jira, confluence, null, null, null, null);
    }

    @Test
    void buildsResolvedConfigForBothModules() {
        ServerProperties properties = props(
                new ServerProperties.JiraSection(true, "https://jira.local", "auto", "jira-pat-1234", "20s"),
                new ServerProperties.ConfluenceSection(true, "https://confluence.local", "v1", "conf-pat-1234", "25s"));

        ResolvedConfig config = ConfigValidator.validate(properties, Map.of());

        assertTrue(config.jira().isPresent());
        assertTrue(config.confluence().isPresent());
        assertEquals("auto", config.jira().get().apiVersion());
        assertEquals(20, config.jira().get().timeout().toSeconds());
        assertEquals(25, config.confluence().get().timeout().toSeconds());
        assertEquals(50, config.limits().defaultPageSize());
        assertEquals(200, config.limits().maxPageSize());
        assertEquals("INFO", config.logging().level());
    }

    @Test
    void allowsDisablingOneModule() {
        ServerProperties properties = props(
                new ServerProperties.JiraSection(false, "", "", "", null),
                new ServerProperties.ConfluenceSection(true, "https://confluence.local", "v1", "pat-12345", null));

        ResolvedConfig config = ConfigValidator.validate(properties, Map.of());

        assertTrue(config.jira().isEmpty());
        assertTrue(config.confluence().isPresent());
    }

    @Test
    void rejectsBothModulesDisabled() {
        ServerProperties properties = props(
                new ServerProperties.JiraSection(false, "", "", "", null),
                new ServerProperties.ConfluenceSection(false, "", "", "", null));

        ConfigException exception = assertThrows(ConfigException.class,
                () -> ConfigValidator.validate(properties, Map.of()));
        assertTrue(exception.getMessage().contains("Не включён ни один модуль"), exception.getMessage());
    }

    @Test
    void allowsEmptyModulesWhenDesktopConnectorsAreEnabled() {
        ServerProperties properties = props(
                new ServerProperties.JiraSection(false, "", "", "", null),
                new ServerProperties.ConfluenceSection(false, "", "", "", null));

        ResolvedConfig config = ConfigValidator.validate(properties, Map.of(), true);

        assertTrue(config.jira().isEmpty());
        assertTrue(config.confluence().isEmpty());
    }

    @Test
    void reportsMissingPatWithEnvironmentVariableName() {
        ServerProperties properties = props(
                new ServerProperties.JiraSection(true, "https://jira.local", "v2", "", null),
                new ServerProperties.ConfluenceSection(false, "", "", "", null));

        ConfigException exception = assertThrows(ConfigException.class,
                () -> ConfigValidator.validate(properties, Map.of("jira.pat", "JIRA_PAT")));
        assertTrue(exception.getMessage().contains("JIRA_PAT"), exception.getMessage());
    }

    @Test
    void reportsInvalidBaseUrlAndApiVersion() {
        ServerProperties properties = props(
                new ServerProperties.JiraSection(true, "ftp://jira.local", "v9", "pat-12345", null),
                new ServerProperties.ConfluenceSection(false, "", "", "", null));

        ConfigException exception = assertThrows(ConfigException.class,
                () -> ConfigValidator.validate(properties, Map.of()));
        assertTrue(exception.getMessage().contains("jira.base-url"), exception.getMessage());
        assertTrue(exception.getMessage().contains("jira.api-version"), exception.getMessage());
    }

    @Test
    void validatesTrustStoreExistence() {
        ServerProperties properties = props(
                new ServerProperties.JiraSection(true, "https://jira.local", "v2", "pat-12345", null),
                new ServerProperties.ConfluenceSection(false, "", "", "", null));
        ServerProperties withSsl = new ServerProperties(null, properties.jira(), properties.confluence(),
                new ServerProperties.HttpSection(null, null,
                        new ServerProperties.SslSection(tempDir.resolve("absent.jks").toString(), "changeit", "")),
                null, null, null);

        ConfigException exception = assertThrows(ConfigException.class,
                () -> ConfigValidator.validate(withSsl, Map.of()));
        assertTrue(exception.getMessage().contains("trust-store"), exception.getMessage());
    }

    @Test
    void acceptsExistingTrustStore() throws Exception {
        Path trustStore = tempDir.resolve("trust.jks");
        Files.write(trustStore, new byte[]{1, 2, 3});

        ServerProperties properties = new ServerProperties(null,
                new ServerProperties.JiraSection(true, "https://jira.local", "v2", "pat-12345", null),
                new ServerProperties.ConfluenceSection(false, "", "", "", null),
                new ServerProperties.HttpSection("5s", null,
                        new ServerProperties.SslSection(trustStore.toString(), "changeit", "")),
                null, null, null);

        ResolvedConfig config = ConfigValidator.validate(properties, Map.of());
        assertEquals(5, config.http().connectTimeout().toSeconds());
        assertTrue(config.http().ssl().hasTrustStore());
        assertFalse(config.http().ssl().toString().contains("changeit"));
    }

    @Test
    void validatesLoggingLevelAndLimits() {
        ServerProperties properties = new ServerProperties(null,
                new ServerProperties.JiraSection(true, "https://jira.local", "v2", "pat-12345", null),
                null, null,
                new ServerProperties.LimitsSection(0, 5000, 10, 10, 50, 0, 99, "1s"),
                new ServerProperties.LoggingSection("VERBOSE", null, null),
                null);

        ConfigException exception = assertThrows(ConfigException.class,
                () -> ConfigValidator.validate(properties, Map.of()));
        String message = exception.getMessage();
        assertTrue(message.contains("logging.level"), message);
        assertTrue(message.contains("limits.default-page-size"), message);
        assertTrue(message.contains("limits.max-page-size"), message);
        assertTrue(message.contains("limits.max-tree-depth"), message);
        assertTrue(message.contains("limits.max-retries"), message);
    }

    @Test
    void appliesProxyDefaults() {
        ServerProperties properties = new ServerProperties(null,
                new ServerProperties.JiraSection(true, "https://jira.local", "v2", "pat-12345", null),
                null,
                new ServerProperties.HttpSection(null,
                        new ServerProperties.ProxySection(true, "proxy.local", null, null, null), null),
                null, null, null);

        ResolvedConfig config = ConfigValidator.validate(properties, Map.of());
        assertTrue(config.http().proxy().enabled());
        assertEquals(8080, config.http().proxy().port());
    }

    @Test
    void normalizesApiVersions() {
        ServerProperties properties = props(
                new ServerProperties.JiraSection(true, "https://jira.local", "V3", "pat-12345", null),
                new ServerProperties.ConfluenceSection(true, "https://confluence.local", "1", "pat-12345", null));

        ResolvedConfig config = ConfigValidator.validate(properties, Map.of());
        assertEquals("v3", config.jira().orElseThrow().apiVersion());
        assertEquals("v1", config.confluence().orElseThrow().apiVersion());
    }

    @Test
    void rejectsUnsupportedConfluenceApiVersion() {
        ServerProperties properties = props(
                null,
                new ServerProperties.ConfluenceSection(true, "https://confluence.local", "v2", "pat-12345", null));

        ConfigException exception = assertThrows(ConfigException.class,
                () -> ConfigValidator.validate(properties, Map.of()));
        assertTrue(exception.getMessage().contains("confluence.api-version"), exception.getMessage());
    }
}
