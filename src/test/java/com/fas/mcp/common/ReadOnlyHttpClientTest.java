package com.company.fas.mcp.common;

import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.exception.AtlassianService;
import com.company.fas.mcp.common.exception.ErrorCode;
import com.company.fas.mcp.common.http.HttpResult;
import com.company.fas.mcp.common.http.ReadOnlyGuard;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.testutil.MockAtlassianServer;
import com.company.fas.mcp.testutil.TestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReadOnlyHttpClientTest {

    private MockAtlassianServer server;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockAtlassianServer();
    }

    @AfterEach
    void tearDown() {
        server.close();
    }

    @Test
    void sendsBearerTokenAndUserAgent() {
        server.respond("/rest/api/2/serverInfo", 200, "{\"version\":\"9.12.0\"}");
        ReadOnlyHttpClient client = TestSupport.httpClient(server.baseUrl(), AtlassianService.JIRA);

        HttpResult result = client.get("/rest/api/2/serverInfo");

        assertEquals(200, result.status());
        assertEquals("Bearer " + TestSupport.TEST_TOKEN, server.lastRequest().header("authorization"));
        assertTrue(server.lastRequest().header("user-agent").startsWith("fas-mcp"));
        assertEquals("GET", server.lastRequest().method());
    }

    @Test
    void encodesQueryParameters() {
        server.respond("/rest/api/2/search", 200, "{}");
        ReadOnlyHttpClient client = TestSupport.httpClient(server.baseUrl(), AtlassianService.JIRA);

        client.get("/rest/api/2/search", Map.of("jql", "project = DEMO AND summary ~ \"личный кабинет\""));

        String query = server.lastRequest().query();
        assertTrue(query.contains("jql="), query);
        assertFalse(query.contains("\""), query);
    }

    @Test
    void mapsAuthenticationFailure() {
        server.respond("/rest/api/2/search", 401, "{\"errorMessages\":[\"Unauthorized\"]}");
        ReadOnlyHttpClient client = TestSupport.httpClient(server.baseUrl(), AtlassianService.JIRA);

        FasMcpException exception = assertThrows(FasMcpException.class,
                () -> client.get("/rest/api/2/search"));

        assertEquals(ErrorCode.JIRA_AUTHENTICATION_FAILED, exception.errorCode());
        assertFalse(exception.getMessage().contains(TestSupport.TEST_TOKEN));
    }

    @Test
    void mapsForbiddenAndNotFound() {
        server.respond("/rest/api/2/issue/DEMO-1", 403, "{}");
        ReadOnlyHttpClient client = TestSupport.httpClient(server.baseUrl(), AtlassianService.JIRA);

        assertEquals(ErrorCode.JIRA_ACCESS_DENIED,
                assertThrows(FasMcpException.class, () -> client.get("/rest/api/2/issue/DEMO-1")).errorCode());

        server.respond("/rest/api/2/issue/DEMO-1", 404, "{}");
        assertEquals(ErrorCode.JIRA_RESOURCE_NOT_FOUND,
                assertThrows(FasMcpException.class, () -> client.get("/rest/api/2/issue/DEMO-1")).errorCode());
    }

    @Test
    void mapsServerErrors() {
        server.respond("/rest/api/2/search", 500, "{}");
        ReadOnlyHttpClient client = TestSupport.httpClient(server.baseUrl(), AtlassianService.JIRA);
        assertEquals(ErrorCode.JIRA_SERVER_ERROR,
                assertThrows(FasMcpException.class, () -> client.get("/rest/api/2/search")).errorCode());

        server.respond("/rest/api/2/search", 503, "{}");
        assertEquals(ErrorCode.JIRA_SERVICE_UNAVAILABLE,
                assertThrows(FasMcpException.class, () -> client.get("/rest/api/2/search")).errorCode());
    }

    @Test
    void reportsRateLimitWithRetryAfter() {
        server.respond("/rest/api/content/search", 429, "{}", Map.of("Retry-After", "120"));
        ReadOnlyHttpClient client = TestSupport.httpClient(server.baseUrl(), AtlassianService.CONFLUENCE);

        FasMcpException exception = assertThrows(FasMcpException.class,
                () -> client.get("/rest/api/content/search"));
        assertEquals(ErrorCode.CONFLUENCE_RATE_LIMITED, exception.errorCode());
        assertEquals(120L, exception.details().get("retry_after_seconds"));
    }

    @Test
    void retriesTransientErrorsWithinLimit() {
        server.respond("/rest/api/2/search", 503, "{}");
        ReadOnlyHttpClient client = TestSupport.httpClient(server.baseUrl(), AtlassianService.JIRA,
                TestSupport.settings(2, Duration.ofMillis(5)), TestSupport.TEST_TOKEN);

        FasMcpException exception = assertThrows(FasMcpException.class,
                () -> client.get("/rest/api/2/search"));

        assertEquals(ErrorCode.JIRA_SERVICE_UNAVAILABLE, exception.errorCode());
        assertEquals(3, server.requests().size(), "1 attempt + 2 retries");
    }

    @Test
    void doesNotAwaitLongRetryAfter() {
        server.respond("/rest/api/2/search", 429, "{}", Map.of("Retry-After", "3600"));
        ReadOnlyHttpClient client = TestSupport.httpClient(server.baseUrl(), AtlassianService.JIRA,
                TestSupport.settings(2, Duration.ofMillis(5)), TestSupport.TEST_TOKEN);

        long started = System.nanoTime();
        assertThrows(FasMcpException.class, () -> client.get("/rest/api/2/search"));
        long elapsedMs = (System.nanoTime() - started) / 1_000_000;

        assertEquals(1, server.requests().size(), "Must not retry when Retry-After exceeds the limit");
        assertTrue(elapsedMs < 2000, "Must not sleep for an hour, elapsed=" + elapsedMs);
    }

    @Test
    void rejectsOversizedResponses() {
        server.respond("/rest/api/2/search", 200, "x".repeat(5000));
        ReadOnlyHttpClient client = TestSupport.httpClient(server.baseUrl(), AtlassianService.JIRA,
                TestSupport.withMaxResponseBytes(1024), TestSupport.TEST_TOKEN);

        FasMcpException exception = assertThrows(FasMcpException.class,
                () -> client.get("/rest/api/2/search"));
        assertEquals(ErrorCode.JIRA_INVALID_RESPONSE, exception.errorCode());
        assertTrue(exception.getMessage().contains("размер"), exception.getMessage());
    }

    @Test
    void mapsDnsFailure() {
        ReadOnlyHttpClient client = TestSupport.httpClient("http://nonexistent-host-for-mcp-test.invalid",
                AtlassianService.JIRA, TestSupport.withTimeout(Duration.ofSeconds(2)), TestSupport.TEST_TOKEN);

        FasMcpException exception = assertThrows(FasMcpException.class,
                () -> client.get("/rest/api/2/serverInfo"));
        assertEquals(ErrorCode.JIRA_DNS_ERROR, exception.errorCode());
    }

    @Test
    void mapsConnectionFailure() {
        ReadOnlyHttpClient client = TestSupport.httpClient("http://127.0.0.1:1", AtlassianService.CONFLUENCE,
                TestSupport.withTimeout(Duration.ofSeconds(2)), TestSupport.TEST_TOKEN);

        FasMcpException exception = assertThrows(FasMcpException.class,
                () -> client.get("/rest/api/space"));
        assertEquals(ErrorCode.CONFLUENCE_CONNECTION_FAILED, exception.errorCode());
    }

    @Test
    void readOnlyGuardAllowsOnlyGet() {
        assertTrue(ReadOnlyGuard.isAllowed("GET"));
        assertTrue(ReadOnlyGuard.isAllowed("get"));
        assertFalse(ReadOnlyGuard.isAllowed("POST"));
        assertFalse(ReadOnlyGuard.isAllowed("PUT"));
        assertFalse(ReadOnlyGuard.isAllowed("PATCH"));
        assertFalse(ReadOnlyGuard.isAllowed("DELETE"));
        assertEquals(ErrorCode.READ_ONLY_VIOLATION,
                assertThrows(FasMcpException.class, () -> ReadOnlyGuard.verifyMethod("POST")).errorCode());
    }

    @Test
    void httpClientExposesNoMutatingMethods() {
        Set<String> mutating = Arrays.stream(ReadOnlyHttpClient.class.getDeclaredMethods())
                .map(Method::getName)
                .filter(name -> name.matches("(?i)(post|put|patch|delete|execute|send)"))
                .collect(Collectors.toSet());
        assertTrue(mutating.isEmpty(), "ReadOnlyHttpClient must not expose mutating methods: " + mutating);
    }
}
