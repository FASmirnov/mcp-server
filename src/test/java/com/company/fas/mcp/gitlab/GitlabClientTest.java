package com.company.fas.mcp.gitlab;

import com.company.fas.mcp.common.auth.AuthProvider;
import com.company.fas.mcp.common.auth.SecretString;
import com.company.fas.mcp.common.exception.AtlassianService;
import com.company.fas.mcp.common.http.HttpClientFactory;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.common.model.PageResult;
import com.company.fas.mcp.testutil.MockAtlassianServer;
import com.company.fas.mcp.testutil.TestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Integration tests for the GitLab client against a mock server, including the
 * {@code PRIVATE-TOKEN} header authentication.
 */
class GitlabClientTest {

    private MockAtlassianServer server;
    private GitlabClient client;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockAtlassianServer();
        ReadOnlyHttpClient http = new ReadOnlyHttpClient(
                HttpClientFactory.create(TestSupport.fastSettings()),
                URI.create(server.baseUrl()),
                AuthProvider.tokenHeader("PRIVATE-TOKEN", SecretString.of(TestSupport.TEST_TOKEN)),
                AtlassianService.GITLAB,
                TestSupport.fastSettings(),
                "fas-mcp-test/0.1.0");
        client = new GitlabClient(http);
    }

    @AfterEach
    void tearDown() {
        server.close();
    }

    @Test
    void sendsPrivateTokenHeader() {
        server.respond("/api/v4/projects", 200, "[]");

        client.projects(1, 20);

        assertEquals(TestSupport.TEST_TOKEN, server.lastRequest().header("private-token"));
    }

    @Test
    void listsProjectsWithMembershipFilter() {
        server.respond("/api/v4/projects", 200,
                "[{\"id\":1,\"path\":\"demo\",\"path_with_namespace\":\"team/demo\"}]",
                Map.of("X-Next-Page", "2", "X-Total", "30"));

        PageResult<Map<String, Object>> page = client.projects(1, 20);

        assertEquals(1, page.items().size());
        assertTrue(page.hasMore());
        String query = server.lastRequest().query();
        assertTrue(query.contains("membership=true"));
        assertTrue(query.contains("per_page=20"));
        assertTrue(query.contains("page=1"));
    }

    @Test
    void listsIssuesWithStateFilter() {
        server.respond("/api/v4/projects/42/issues", 200,
                "[{\"iid\":7,\"title\":\"Bug\",\"state\":\"opened\"}]");

        PageResult<Map<String, Object>> page = client.issues("42", "opened", 1, 20);

        assertEquals(1, page.items().size());
        assertEquals("/api/v4/projects/42/issues", server.lastRequest().path());
        assertTrue(server.lastRequest().query().contains("state=opened"));
        assertFalse(page.hasMore());
    }

    @Test
    void listsIssueNotes() {
        server.respond("/api/v4/projects/42/issues/7/notes", 200,
                "[{\"id\":11,\"body\":\"note\"}]");

        PageResult<Map<String, Object>> page = client.issueNotes("42", 7, 1, 20);

        assertEquals(1, page.items().size());
        assertEquals("/api/v4/projects/42/issues/7/notes", server.lastRequest().path());
    }

    @Test
    void listsMergeRequests() {
        server.respond("/api/v4/projects/42/merge_requests", 200,
                "[{\"iid\":3,\"title\":\"MR\",\"state\":\"opened\"}]");

        PageResult<Map<String, Object>> page = client.mergeRequests("42", "opened", 1, 20);

        assertEquals(1, page.items().size());
        assertEquals("/api/v4/projects/42/merge_requests", server.lastRequest().path());
        assertTrue(server.lastRequest().query().contains("state=opened"));
    }
}
