package com.company.fas.mcp.jira;

import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.exception.ErrorCode;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.common.model.PageResult;
import com.company.fas.mcp.jira.model.JiraComment;
import com.company.fas.mcp.jira.model.JiraIssue;
import com.company.fas.mcp.jira.model.JiraIssueDetails;
import com.company.fas.mcp.jira.model.JiraIssueLink;
import com.company.fas.mcp.jira.model.JiraProject;
import com.company.fas.mcp.testutil.MockAtlassianServer;
import com.company.fas.mcp.testutil.TestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JiraClientTest {

    private MockAtlassianServer server;
    private JiraClient client;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockAtlassianServer();
        ReadOnlyHttpClient httpClient = TestSupport.httpClient(server.baseUrl(),
                com.company.fas.mcp.common.exception.AtlassianService.JIRA);
        client = new JiraClient(httpClient, new JiraApiVersionResolver(httpClient, "v2"));
    }

    @AfterEach
    void tearDown() {
        server.close();
    }

    @Test
    void cloudV3SearchUsesSearchJqlEndpoint() {
        JiraClient cloudClient = new JiraClient(httpClient(), new JiraApiVersionResolver(httpClient(), "v3"), true);
        server.respond("/rest/api/3/search/jql", 200, TestSupport.fixture("jira/search-response.json"));

        PageResult<JiraIssue> page = cloudClient.search("project = DEMO", 0, 2, List.of());

        assertEquals(2, page.items().size());
        assertEquals("/rest/api/3/search/jql", server.lastRequest().path());
    }

    @Test
    void cloudV3ExtractsDescriptionFromAdf() {
        String adfIssue = """
                {"issues":[{"id":"1","key":"CLOUD-1","fields":{"summary":"ADF task",
                "description":{"type":"doc","version":1,"content":[{"type":"paragraph","content":[{"type":"text","text":"Hello "},{"type":"text","text":"world"}]}]}}}],
                "startAt":0,"maxResults":50,"total":1}""";
        JiraClient cloudClient = new JiraClient(httpClient(), new JiraApiVersionResolver(httpClient(), "v3"), true);
        server.respond("/rest/api/3/search/jql", 200, adfIssue);

        PageResult<JiraIssue> page = cloudClient.search("project = CLOUD", 0, 50, List.of());

        assertEquals("Hello world", page.items().get(0).description());
    }

    private ReadOnlyHttpClient httpClient() {
        return TestSupport.httpClient(server.baseUrl(), com.company.fas.mcp.common.exception.AtlassianService.JIRA);
    }

    @Test
    void searchesIssuesWithPagination() {
        server.respond("/rest/api/2/search", 200, TestSupport.fixture("jira/search-response.json"));

        PageResult<JiraIssue> page = client.search("project = DEMO", 0, 2, List.of("customfield_10010"));

        assertEquals(2, page.items().size());
        assertEquals(3, page.total());
        assertTrue(page.hasMore());

        JiraIssue first = page.items().get(0);
        assertEquals("DEMO-1", first.key());
        assertEquals("Требования к личному кабинету", first.summary());
        assertEquals("Open", first.status().name());
        assertEquals("High", first.priority().name());
        assertEquals("Story", first.issueType().name());
        assertEquals("Иван Иванов", first.assignee().displayName());
        assertEquals("Анна Петрова", first.reporter().displayName());
        assertEquals("DEMO", first.project().key());
        assertEquals(List.of("requirements", "mvp"), first.labels());
        assertEquals(List.of("Backend"), first.components());
        assertEquals(List.of("1.0"), first.fixVersions());
        assertTrue(first.additionalFields().containsKey("customfield_10010"));

        String query = server.lastRequest().query();
        assertTrue(query.contains("startAt=0"), query);
        assertTrue(query.contains("maxResults=2"), query);
        assertTrue(query.contains("fields="), query);
    }

    @Test
    void handlesIssuesWithMissingFields() {
        server.respond("/rest/api/2/search", 200, TestSupport.fixture("jira/search-response.json"));

        PageResult<JiraIssue> page = client.search("project = DEMO", 0, 2, List.of());
        JiraIssue second = page.items().get(1);

        assertEquals("DEMO-2", second.key());
        assertNull(second.description());
        assertNull(second.priority());
        assertNull(second.assignee());
        assertEquals(List.of(), second.labels());
    }

    @Test
    void returnsFullIssueDetails() {
        server.respond("/rest/api/2/field", 200, TestSupport.fixture("jira/field-response.json"));
        server.respond("/rest/api/2/issue/DEMO-1", 200, TestSupport.fixture("jira/issue-response.json"));

        JiraIssueDetails issue = client.getIssue("DEMO-1", List.of());

        assertEquals("DEMO-1", issue.key());
        assertEquals("Требования к личному кабинету", issue.summary());
        assertEquals("Open", issue.status().name());
        assertEquals("Иван Иванов", issue.assignee().displayName());
        assertEquals("Анна Петрова", issue.creator().displayName());
        assertEquals("2024-03-01", issue.dueDate());
        assertEquals(List.of("Backend"), issue.components());
        assertEquals(List.of("1.0"), issue.fixVersions());
        assertEquals(List.of("0.9"), issue.versions());
        assertEquals("Fixed", issue.resolution().name());
        assertEquals("Chrome 120", issue.environment());
        assertEquals("DEMO-100", issue.parent().key());
        assertEquals(1, issue.subtasks().size());
        assertEquals("DEMO-3", issue.subtasks().get(0).key());
        assertEquals(2, issue.links().size());

        JiraIssueLink outward = issue.links().get(0);
        assertEquals("Blocks", outward.type());
        assertEquals("outward", outward.direction());
        assertEquals("blocks", outward.relation());
        assertEquals("DEMO-4", outward.linkedIssueKey());
        assertEquals("Связанная задача", outward.summary());
        assertEquals("In Progress", outward.status());

        assertEquals(2, issue.customFields().size());
        assertEquals("Sprint", issue.customFields().get(0).name());
    }

    @Test
    void worksWhenFieldMetadataIsUnavailable() {
        server.respond("/rest/api/2/field", 403, "{}");
        server.respond("/rest/api/2/issue/DEMO-1", 200, TestSupport.fixture("jira/issue-response.json"));

        JiraIssueDetails issue = client.getIssue("DEMO-1", List.of());
        assertEquals(2, issue.customFields().size());
        assertEquals("customfield_10010", issue.customFields().get(0).name());
    }

    @Test
    void returnsComments() {
        server.respond("/rest/api/2/issue/DEMO-1/comment", 200, TestSupport.fixture("jira/comments-response.json"));

        PageResult<JiraComment> page = client.getComments("DEMO-1", 0, 2);

        assertEquals(2, page.items().size());
        assertEquals(3, page.total());
        assertTrue(page.hasMore());
        assertEquals("Первый комментарий", page.items().get(0).body());
        assertEquals("Иван Иванов", page.items().get(0).author().displayName());
        assertEquals("2024-01-12T10:00:00.000+0300", page.items().get(0).created());
    }

    @Test
    void returnsLinks() {
        server.respond("/rest/api/2/issue/DEMO-1", 200, TestSupport.fixture("jira/issue-response.json"));

        List<JiraIssueLink> links = client.getLinks("DEMO-1");

        assertEquals(2, links.size());
        assertEquals("inward", links.get(1).direction());
        assertEquals("DEMO-5", links.get(1).linkedIssueKey());
        assertEquals("relates to", links.get(1).relation());
    }

    @Test
    void returnsProjects() {
        server.respond("/rest/api/2/project", 200, TestSupport.fixture("jira/projects-response.json"));

        List<JiraProject> projects = client.getProjects();

        assertEquals(2, projects.size());
        assertEquals("DEMO", projects.get(0).key());
        assertEquals("software", projects.get(0).projectType());
        assertEquals("Иван Иванов", projects.get(0).lead().displayName());
        assertNull(projects.get(1).description());
    }

    @Test
    void mapsIssueNotFound() {
        server.respond("/rest/api/2/issue/UNKNOWN-1", 404,
                "{\"errorMessages\":[\"Issue does not exist or you do not have permission to see it.\"],\"errors\":{}}");

        FasMcpException exception = assertThrows(FasMcpException.class,
                () -> client.getIssue("UNKNOWN-1", List.of()));

        assertEquals(ErrorCode.JIRA_RESOURCE_NOT_FOUND, exception.errorCode());
        assertTrue(exception.getMessage().contains("Issue does not exist"), exception.getMessage());
    }

    @Test
    void mapsInvalidJson() {
        server.respond("/rest/api/2/project", 200, "<html>not json</html>");

        FasMcpException exception = assertThrows(FasMcpException.class, () -> client.getProjects());
        assertEquals(ErrorCode.JIRA_INVALID_RESPONSE, exception.errorCode());
    }

    @Test
    void encodesIssueKeyInPath() {
        server.respond("/rest/api/2/issue/DEMO-1/comment", 200, TestSupport.fixture("jira/comments-response.json"));

        client.getComments("DEMO-1", 0, 10);

        assertEquals("/rest/api/2/issue/DEMO-1/comment", server.lastRequest().path());
        assertFalse(server.lastRequest().path().contains("%20"));
    }
}
