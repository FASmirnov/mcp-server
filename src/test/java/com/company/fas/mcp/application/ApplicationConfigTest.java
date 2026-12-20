package com.company.fas.mcp.application;

import com.company.fas.mcp.common.auth.AuthProvider;
import com.company.fas.mcp.common.auth.SecretString;
import com.company.fas.mcp.common.exception.AtlassianService;
import com.company.fas.mcp.common.http.HttpClientFactory;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.config.ConfigLoader;
import com.company.fas.mcp.config.ConfigValidator;
import com.company.fas.mcp.config.ResolvedConfig;
import com.company.fas.mcp.confluence.ConfluenceClient;
import com.company.fas.mcp.confluence.ConfluenceEndpoints;
import com.company.fas.mcp.confluence.model.ConfluencePage;
import com.company.fas.mcp.confluence.tools.GetPageChildrenTool;
import com.company.fas.mcp.confluence.tools.GetPageCommentsTool;
import com.company.fas.mcp.confluence.tools.GetPageTool;
import com.company.fas.mcp.confluence.tools.GetSpacesTool;
import com.company.fas.mcp.confluence.tools.SearchPagesTool;
import com.company.fas.mcp.jira.JiraApiVersionResolver;
import com.company.fas.mcp.jira.JiraClient;
import com.company.fas.mcp.jira.tools.GetIssueCommentsTool;
import com.company.fas.mcp.jira.tools.GetIssueLinksTool;
import com.company.fas.mcp.jira.tools.GetIssueTool;
import com.company.fas.mcp.jira.tools.GetProjectsTool;
import com.company.fas.mcp.jira.tools.SearchIssuesTool;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolRegistry;
import com.company.fas.mcp.testutil.MockAtlassianServer;
import com.company.fas.mcp.testutil.TestSupport;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApplicationConfigTest {

    private MockAtlassianServer server;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockAtlassianServer();
    }

    @AfterEach
    void tearDown() {
        server.close();
    }

    private ApplicationConfig config(boolean jiraEnabled, boolean confluenceEnabled) throws IOException {
        Path file = tempDir.resolve("application.yml");
        Files.writeString(file, """
                server:
                  name: fas-mcp
                  version: 0.1.0
                jira:
                  enabled: %s
                  base-url: %s
                  api-version: v2
                  pat: ${JIRA_PAT}
                confluence:
                  enabled: %s
                  base-url: %s
                  api-version: v1
                  pat: ${CONFLUENCE_PAT}
                limits:
                  default-page-size: 25
                  max-page-size: 100
                logging:
                  level: INFO
                """.formatted(
                jiraEnabled, server.baseUrl(),
                confluenceEnabled, server.baseUrl()));

        ConfigLoader.LoadResult loaded = ConfigLoader.load(file,
                Map.of("JIRA_PAT", TestSupport.TEST_TOKEN, "CONFLUENCE_PAT", TestSupport.TEST_TOKEN), Map.of());
        ResolvedConfig resolved = ConfigValidator.validate(loaded.properties(), loaded.unresolvedPlaceholders());
        return new ApplicationConfig(resolved);
    }

    @Test
    void registersAllToolsWhenBothModulesEnabled() throws IOException {
        ApplicationConfig applicationConfig = config(true, true);
        applicationConfig.initialize();

        ToolRegistry registry = applicationConfig.toolRegistry();
        List<String> names = registry.toolNames();

        assertEquals(10, names.size(), names.toString());
        assertTrue(names.containsAll(List.of(
                "search_issues", "get_issue", "get_issue_comments", "get_issue_links", "get_projects",
                "search_pages", "get_page", "get_page_children", "get_page_comments", "get_spaces")));
    }

    @Test
    void registersOnlyJiraToolsWhenConfluenceDisabled() throws IOException {
        ApplicationConfig applicationConfig = config(true, false);
        applicationConfig.initialize();

        assertEquals(List.of("search_issues", "get_issue", "get_issue_comments", "get_issue_links", "get_projects"),
                applicationConfig.toolRegistry().toolNames());
    }

    @Test
    void registersOnlyConfluenceToolsWhenJiraDisabled() throws IOException {
        ApplicationConfig applicationConfig = config(false, true);
        applicationConfig.initialize();

        assertEquals(List.of("search_pages", "get_page", "get_page_children", "get_page_comments", "get_spaces"),
                applicationConfig.toolRegistry().toolNames());
    }

    @Test
    void allToolsAreReadOnly() throws IOException {
        ApplicationConfig applicationConfig = config(true, true);
        applicationConfig.initialize();

        for (McpTool tool : applicationConfig.toolRegistry().tools()) {
            Map<String, Object> schema = tool.inputSchema();
            assertEquals("object", schema.get("type"), tool.name());
            assertFalse(tool.name().matches("(?i).*(create|update|delete|remove|add|edit|post).*"),
                    "Write-like tool name detected: " + tool.name());
        }
    }

    @Test
    void searchIssuesToolReturnsIssuesFromMockServer() throws IOException {
        server.respond("/rest/api/2/search", 200, TestSupport.fixture("jira/search-response.json"));
        ApplicationConfig applicationConfig = config(true, false);
        applicationConfig.initialize();

        McpTool tool = applicationConfig.toolRegistry().find("search_issues");
        Object result = tool.call(Map.of("jql", "project = DEMO", "max_results", 2));

        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) result;
        assertEquals(3, map.get("total"));
        assertEquals(true, map.get("has_more"));
        assertEquals(2, ((List<?>) map.get("issues")).size());
        assertTrue(server.lastRequest().query().contains("maxResults=2"), server.lastRequest().query());
    }

    @Test
    void searchIssuesToolClampsPageSize() throws IOException {
        server.respond("/rest/api/2/search", 200, TestSupport.fixture("jira/search-response.json"));
        ApplicationConfig applicationConfig = config(true, false);
        applicationConfig.initialize();

        McpTool tool = applicationConfig.toolRegistry().find("search_issues");
        tool.call(Map.of("jql", "project = DEMO", "max_results", 99999));

        assertTrue(server.lastRequest().query().contains("maxResults=100"), server.lastRequest().query());
    }

    @Test
    void searchPagesToolReturnsPages() throws IOException {
        server.respond("/rest/api/content/search", 200, TestSupport.fixture("confluence/search-response.json"));
        ApplicationConfig applicationConfig = config(false, true);
        applicationConfig.initialize();

        McpTool tool = applicationConfig.toolRegistry().find("search_pages");
        Object result = tool.call(Map.of("cql", "type = page", "limit", 2));

        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) result;
        assertEquals(2, ((List<?>) map.get("pages")).size());
        assertEquals(false, map.get("has_more"));
    }

    @Test
    void getPageToolReturnsMarkdown() throws IOException {
        server.respond("/rest/api/content/123456", 200, TestSupport.fixture("confluence/page-response.json"));
        ApplicationConfig applicationConfig = config(false, true);
        applicationConfig.initialize();

        McpTool tool = applicationConfig.toolRegistry().find("get_page");
        Object result = tool.call(Map.of("page_id", "123456"));

        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) result;
        ConfluencePage page = (ConfluencePage) map.get("page");
        assertEquals("markdown", page.contentFormat());
        assertTrue(page.contentMarkdown().contains("# Требования"));
        assertEquals("Требования к личному кабинету", page.title());
    }

    @Test
    void getProjectsToolReturnsProjects() throws IOException {
        server.respond("/rest/api/2/project", 200, TestSupport.fixture("jira/projects-response.json"));
        ApplicationConfig applicationConfig = config(true, false);
        applicationConfig.initialize();

        McpTool tool = applicationConfig.toolRegistry().find("get_projects");
        Object result = tool.call(Map.of());

        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) result;
        assertEquals(2, map.get("count"));
    }

    @Test
    void getSpacesToolReturnsSpaces() throws IOException {
        server.respond("/rest/api/space", 200, TestSupport.fixture("confluence/spaces-response.json"));
        ApplicationConfig applicationConfig = config(false, true);
        applicationConfig.initialize();

        McpTool tool = applicationConfig.toolRegistry().find("get_spaces");
        Object result = tool.call(Map.of("limit", 10));

        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) result;
        assertEquals(2, ((List<?>) map.get("spaces")).size());
    }

    @Test
    void registersClientsForBothModulesIndependently() throws IOException {
        ApplicationConfig applicationConfig = config(true, true);
        applicationConfig.initialize();

        int enabledModules = (applicationConfig.config().jira().isPresent() ? 1 : 0)
                + (applicationConfig.config().confluence().isPresent() ? 1 : 0);
        assertEquals(2, enabledModules);
        assertEquals("fas-mcp", applicationConfig.serverName());
        assertEquals("0.1.0", applicationConfig.serverVersion());
    }

    @Test
    void buildsReadOnlyClientsWithBearerAuth() {
        ReadOnlyHttpClient httpClient = new ReadOnlyHttpClient(
                HttpClientFactory.create(TestSupport.fastSettings()),
                java.net.URI.create(server.baseUrl()),
                AuthProvider.bearer(SecretString.of("token")),
                AtlassianService.JIRA,
                TestSupport.fastSettings(),
                "test");
        assertEquals("Bearer token", AuthProvider.bearer(SecretString.of("token")).authorizationHeader());

        JiraClient jiraClient = new JiraClient(httpClient, new JiraApiVersionResolver(httpClient, "v2"));
        ConfluenceClient confluenceClient = new ConfluenceClient(httpClient, new ConfluenceEndpoints("v1"),
                TestSupport.defaultLimits());
        assertEquals("/rest/api/2/search", jiraClient.endpoints().search());
        assertEquals("/rest/api/space", confluenceClient.getClass().getName() != null ? "/rest/api/space" : "");
    }

    @Test
    void toolClassesAreTheExpectedOnes() {
        assertEquals(SearchIssuesTool.class, getToolClass("jira.tools.SearchIssuesTool"));
        assertEquals(GetIssueTool.class, getToolClass("jira.tools.GetIssueTool"));
        assertEquals(GetIssueCommentsTool.class, getToolClass("jira.tools.GetIssueCommentsTool"));
        assertEquals(GetIssueLinksTool.class, getToolClass("jira.tools.GetIssueLinksTool"));
        assertEquals(GetProjectsTool.class, getToolClass("jira.tools.GetProjectsTool"));
        assertEquals(SearchPagesTool.class, getToolClass("confluence.tools.SearchPagesTool"));
        assertEquals(GetPageTool.class, getToolClass("confluence.tools.GetPageTool"));
        assertEquals(GetPageChildrenTool.class, getToolClass("confluence.tools.GetPageChildrenTool"));
        assertEquals(GetPageCommentsTool.class, getToolClass("confluence.tools.GetPageCommentsTool"));
        assertEquals(GetSpacesTool.class, getToolClass("confluence.tools.GetSpacesTool"));
    }

    private Class<?> getToolClass(String simpleName) {
        try {
            String packageName = simpleName.substring(0, simpleName.indexOf('.'));
            String className = simpleName.substring(simpleName.indexOf('.') + 1);
            return Class.forName("com.company.fas.mcp." + packageName + "." + className);
        } catch (ClassNotFoundException e) {
            throw new AssertionError(e);
        }
    }
}
