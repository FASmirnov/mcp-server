package com.company.fas.mcp.bitbucket.cloud;

import com.company.fas.mcp.bitbucket.BitbucketApi;
import com.company.fas.mcp.common.exception.AtlassianService;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.common.model.PageResult;
import com.company.fas.mcp.testutil.MockAtlassianServer;
import com.company.fas.mcp.testutil.TestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BitbucketCloudClientTest {

    private MockAtlassianServer server;
    private BitbucketApi client;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockAtlassianServer();
        ReadOnlyHttpClient http = TestSupport.httpClient(server.baseUrl(), AtlassianService.BITBUCKET);
        client = new BitbucketCloudClient(http);
    }

    @AfterEach
    void tearDown() {
        server.close();
    }

    @Test
    void listsWorkspacesAsProjects() {
        server.respond("/2.0/workspaces", 200, """
                {"pagelen":50,"page":1,"size":1,"next":"https://api.bitbucket.org/2.0/workspaces?page=2",
                 "values":[{"slug":"myws","name":"My Workspace","uuid":"{abc}"}]}""");

        PageResult<Map<String, Object>> page = client.projects(0, 50);

        assertEquals(1, page.items().size());
        assertEquals("myws", page.items().get(0).get("slug"));
        assertTrue(page.hasMore());
        assertEquals("/2.0/workspaces", server.lastRequest().path());
        assertTrue(server.lastRequest().query().contains("pagelen=50"));
    }

    @Test
    void listsPullRequestsWithStateFilter() {
        server.respond("/2.0/repositories/myws/myrepo/pullrequests", 200, """
                {"pagelen":10,"page":1,"size":1,"values":[{"id":7,"title":"Feature","state":"OPEN"}]}""");

        PageResult<Map<String, Object>> page = client.pullRequests("myws", "myrepo", "open", 0, 10);

        assertEquals(1, page.items().size());
        assertEquals(7, ((Number) page.items().get(0).get("id")).intValue());
        assertFalse(page.hasMore());
        String query = server.lastRequest().query();
        assertTrue(query.contains("state=OPEN"));
        assertTrue(query.contains("pagelen=10"));
    }

    @Test
    void mapsOffsetStartToPageNumber() {
        server.respond("/2.0/repositories/myws/myrepo/commits", 200,
                "{\"pagelen\":10,\"page\":3,\"size\":25,\"values\":[]}");

        PageResult<Map<String, Object>> page = client.commits("myws", "myrepo", 20, 10);

        assertEquals(20, page.startAt());
        assertTrue(server.lastRequest().query().contains("page=3"));
    }

    @Test
    void getsPullRequestComments() {
        server.respond("/2.0/repositories/myws/myrepo/pullrequests/7/comments", 200, """
                {"pagelen":10,"page":1,"size":1,"values":[{"id":1,"content":{"raw":"lgtm"}}]}""");

        PageResult<Map<String, Object>> page = client.pullRequestComments("myws", "myrepo", 7, 0, 10);

        assertEquals(1, page.items().size());
        assertEquals("/2.0/repositories/myws/myrepo/pullrequests/7/comments", server.lastRequest().path());
    }
}
