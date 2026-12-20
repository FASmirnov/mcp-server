package com.company.fas.mcp.bitbucket;

import com.company.fas.mcp.common.exception.AtlassianService;
import com.company.fas.mcp.common.exception.ErrorCode;
import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.model.PageResult;
import com.company.fas.mcp.testutil.MockAtlassianServer;
import com.company.fas.mcp.testutil.TestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Integration tests for the Bitbucket Data Center client against a mock server.
 */
class BitbucketClientTest {

    private MockAtlassianServer server;
    private BitbucketClient client;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockAtlassianServer();
        client = new BitbucketClient(TestSupport.httpClient(server.baseUrl(), AtlassianService.BITBUCKET));
    }

    @AfterEach
    void tearDown() {
        server.close();
    }

    @Test
    void listsProjects() {
        server.respond("/rest/api/1.0/projects", 200, """
                {"size":1,"limit":25,"start":0,"isLastPage":true,
                 "values":[{"key":"PROJ","name":"Project"}]}""");

        PageResult<Map<String, Object>> page = client.projects(0, 25);

        assertEquals(1, page.items().size());
        assertEquals("PROJ", page.items().get(0).get("key"));
        assertFalse(page.hasMore());
        assertEquals("/rest/api/1.0/projects", server.lastRequest().path());
        assertTrue(server.lastRequest().query().contains("start=0"));
        assertTrue(server.lastRequest().query().contains("limit=25"));
    }

    @Test
    void listsPullRequestsWithStateFilter() {
        server.respond("/rest/api/1.0/projects/PROJ/repos/repo/pull-requests", 200, """
                {"size":1,"limit":25,"start":0,"isLastPage":true,
                 "values":[{"id":3,"title":"Feature","state":"OPEN"}]}""");

        PageResult<Map<String, Object>> page = client.pullRequests("PROJ", "repo", "open", 0, 25);

        assertEquals(1, page.items().size());
        assertEquals(3, ((Number) page.items().get(0).get("id")).intValue());
        String query = server.lastRequest().query();
        assertTrue(query.contains("state=OPEN"));
        assertTrue(query.contains("order=NEWEST"));
    }

    @Test
    void filtersPullRequestCommentsToCommentedActivities() {
        server.respond("/rest/api/1.0/projects/PROJ/repos/repo/pull-requests/7/activities", 200, """
                {"size":3,"limit":25,"start":0,"isLastPage":true,"values":[
                  {"action":"COMMENTED","comment":{"id":5,"text":"looks good"}},
                  {"action":"OPENED"},
                  {"action":"COMMENTED","comment":{"id":6,"text":"nit"}}]}""");

        PageResult<Map<String, Object>> page = client.pullRequestComments("PROJ", "repo", 7, 0, 25);

        assertEquals(2, page.items().size());
        assertEquals(5, ((Number) page.items().get(0).get("id")).intValue());
        assertEquals(6, ((Number) page.items().get(1).get("id")).intValue());
    }

    @Test
    void listsCommitsIncludingMerges() {
        server.respond("/rest/api/1.0/projects/PROJ/repos/repo/commits", 200, """
                {"size":1,"limit":10,"start":0,"isLastPage":true,
                 "values":[{"id":"abc123","message":"msg"}]}""");

        PageResult<Map<String, Object>> page = client.commits("PROJ", "repo", 0, 10);

        assertEquals(1, page.items().size());
        assertTrue(server.lastRequest().query().contains("merges=include"));
    }

    @Test
    void mapsNotFoundToResourceNotFound() {
        server.respond("/rest/api/1.0/projects/PROJ/repos/repo/pull-requests/99", 404,
                "{\"errors\":[{\"message\":\"not found\"}]}");

        FasMcpException error = assertThrows(FasMcpException.class,
                () -> client.pullRequest("PROJ", "repo", 99));
        assertEquals(ErrorCode.BITBUCKET_RESOURCE_NOT_FOUND, error.errorCode());
    }
}
