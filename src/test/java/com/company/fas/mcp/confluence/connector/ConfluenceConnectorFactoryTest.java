package com.company.fas.mcp.confluence.connector;

import com.company.fas.mcp.connector.AuthMethod;
import com.company.fas.mcp.connector.ConnectorInstance;
import com.company.fas.mcp.config.ConfigException;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests for Confluence Cloud specifics: {@code /wiki} context path handling
 * and cloud auth restrictions.
 */
class ConfluenceConnectorFactoryTest {

    @Test
    void cloudBaseUrlAppendsWiki() {
        ConnectorInstance root = instance("cloud", "https://example.com");
        assertEquals(URI.create("https://example.com/wiki"), ConfluenceConnectorFactory.confluenceBaseUrl(root));

        ConnectorInstance withWiki = instance("cloud", "https://example.com/wiki");
        assertEquals(URI.create("https://example.com/wiki"), ConfluenceConnectorFactory.confluenceBaseUrl(withWiki));
    }

    @Test
    void datacenterBaseUrlUnchanged() {
        ConnectorInstance dc = instance("datacenter", "https://example.com");
        assertEquals(URI.create("https://example.com"), ConfluenceConnectorFactory.confluenceBaseUrl(dc));
    }

    @Test
    void cloudRejectsPatAuth() {
        ConnectorInstance instance = new ConnectorInstance("t", "confluence", "c", false,
                URI.create("https://example.com"), "cloud", "auto", Duration.ofSeconds(5),
                AuthMethod.PAT, null, "t", true, true);
        assertThrows(ConfigException.class, () -> new ConfluenceConnectorFactory().validate(instance));
    }

    private static ConnectorInstance instance(String deployment, String baseUrl) {
        return new ConnectorInstance("t", "confluence", "c", false,
                URI.create(baseUrl), deployment, "auto", Duration.ofSeconds(5),
                AuthMethod.USERNAME_PASSWORD, "user@example.com", "t", true, true);
    }
}
