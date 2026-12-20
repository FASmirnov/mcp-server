package com.company.fas.mcp.testutil;

import com.company.fas.mcp.common.auth.AuthProvider;
import com.company.fas.mcp.common.auth.SecretString;
import com.company.fas.mcp.common.exception.AtlassianService;
import com.company.fas.mcp.common.http.HttpClientFactory;
import com.company.fas.mcp.common.http.HttpSettings;
import com.company.fas.mcp.common.http.ProxySettings;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.common.http.SslSettings;
import com.company.fas.mcp.config.Limits;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/**
 * Builders for tests: HTTP settings, clients and fixtures.
 */
public final class TestSupport {

    public static final String TEST_TOKEN = "test-secret-token-0123456789";

    private TestSupport() {
    }

    public static HttpSettings fastSettings() {
        return new HttpSettings(Duration.ofSeconds(2), Duration.ofSeconds(3), 10 * 1024 * 1024,
                0, Duration.ofSeconds(1), ProxySettings.disabled(), SslSettings.none());
    }

    public static HttpSettings settings(int maxRetries, Duration maxRetryWait) {
        return new HttpSettings(Duration.ofSeconds(2), Duration.ofSeconds(3), 10 * 1024 * 1024,
                maxRetries, maxRetryWait, ProxySettings.disabled(), SslSettings.none());
    }

    public static HttpSettings withTimeout(Duration timeout) {
        return new HttpSettings(Duration.ofSeconds(1), timeout, 10 * 1024 * 1024,
                0, Duration.ofSeconds(1), ProxySettings.disabled(), SslSettings.none());
    }

    public static HttpSettings withMaxResponseBytes(int maxBytes) {
        return new HttpSettings(Duration.ofSeconds(2), Duration.ofSeconds(3), maxBytes,
                0, Duration.ofSeconds(1), ProxySettings.disabled(), SslSettings.none());
    }

    public static ReadOnlyHttpClient httpClient(String baseUrl, AtlassianService service) {
        return httpClient(baseUrl, service, fastSettings(), TEST_TOKEN);
    }

    public static ReadOnlyHttpClient httpClient(String baseUrl, AtlassianService service, HttpSettings settings, String token) {
        return new ReadOnlyHttpClient(
                HttpClientFactory.create(settings),
                URI.create(baseUrl),
                AuthProvider.bearer(SecretString.of(token)),
                service,
                settings,
                "fas-mcp-test/0.1.0");
    }

    public static Limits defaultLimits() {
        return new Limits(50, 200, 10 * 1024 * 1024, 200_000, 3, 200, 0, Duration.ofSeconds(1));
    }

    public static Limits limits(int defaultPageSize, int maxPageSize) {
        return new Limits(defaultPageSize, maxPageSize, 10 * 1024 * 1024, 200_000, 3, 200, 0, Duration.ofSeconds(1));
    }

    public static String fixture(String path) {
        try {
            Path file = Path.of("src/test/resources/fixtures", path);
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Fixture not found: " + path, e);
        }
    }
}
