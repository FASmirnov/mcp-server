package com.company.fas.mcp.jira;

import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.exception.ErrorCode;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.testutil.MockAtlassianServer;
import com.company.fas.mcp.testutil.TestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JiraApiVersionResolverTest {

    private MockAtlassianServer server;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockAtlassianServer();
    }

    @AfterEach
    void tearDown() {
        server.close();
    }

    private JiraApiVersionResolver resolver(String configured) {
        ReadOnlyHttpClient httpClient = TestSupport.httpClient(server.baseUrl(),
                com.company.fas.mcp.common.exception.AtlassianService.JIRA);
        return new JiraApiVersionResolver(httpClient, configured);
    }

    @Test
    void usesConfiguredVersionWithoutProbing() {
        assertEquals("v3", resolver("v3").resolve());
        assertEquals(0, server.requests().size());
    }

    @Test
    void autoDetectsV2() {
        server.respond("/rest/api/2/serverInfo", 200, "{\"version\":\"9.12.0\"}");
        assertEquals("v2", resolver("auto").resolve());
        assertEquals("/rest/api/2/serverInfo", server.lastRequest().path());
    }

    @Test
    void fallsBackToV3WhenV2IsMissing() {
        server.respond("/rest/api/2/serverInfo", 404, "{}");
        server.respond("/rest/api/3/serverInfo", 200, "{\"version\":\"10.0.0\"}");

        assertEquals("v3", resolver("auto").resolve());
    }

    @Test
    void propagatesAuthenticationErrors() {
        server.respond("/rest/api/2/serverInfo", 401, "{}");

        FasMcpException exception = assertThrows(FasMcpException.class, () -> resolver("auto").resolve());
        assertEquals(ErrorCode.JIRA_AUTHENTICATION_FAILED, exception.errorCode());
    }

    @Test
    void cachesResolvedVersion() {
        server.respond("/rest/api/2/serverInfo", 200, "{}");
        JiraApiVersionResolver resolver = resolver("auto");

        resolver.resolve();
        resolver.resolve();

        assertEquals(1, server.requests().size());
    }
}
