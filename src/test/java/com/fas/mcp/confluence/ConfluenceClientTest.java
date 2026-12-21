package com.company.fas.mcp.confluence;

import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.exception.ErrorCode;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.common.model.PageResult;
import com.company.fas.mcp.confluence.model.ConfluenceChildPage;
import com.company.fas.mcp.confluence.model.ConfluenceComment;
import com.company.fas.mcp.confluence.model.ConfluencePage;
import com.company.fas.mcp.confluence.model.ConfluencePageSummary;
import com.company.fas.mcp.confluence.model.ConfluenceSpace;
import com.company.fas.mcp.testutil.MockAtlassianServer;
import com.company.fas.mcp.testutil.TestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfluenceClientTest {

    private MockAtlassianServer server;
    private ConfluenceClient client;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockAtlassianServer();
        ReadOnlyHttpClient httpClient = TestSupport.httpClient(server.baseUrl(),
                com.company.fas.mcp.common.exception.AtlassianService.CONFLUENCE);
        client = new ConfluenceClient(httpClient, new ConfluenceEndpoints("v1"), TestSupport.defaultLimits());
    }

    @AfterEach
    void tearDown() {
        server.close();
    }

    @Test
    void searchesPagesWithCql() {
        server.respond("/rest/api/content/search", 200, TestSupport.fixture("confluence/search-response.json"));

        PageResult<ConfluencePageSummary> page = client.search("type = page", null, 0, 2);

        assertEquals(2, page.items().size());
        assertEquals(2, page.total());
        assertFalse(page.hasMore());

        ConfluencePageSummary first = page.items().get(0);
        assertEquals("123456", first.pageId());
        assertEquals("Требования к личному кабинету", first.title());
        assertEquals("BA", first.spaceKey());
        assertEquals("Business Analysis", first.spaceName());
        assertEquals("https://confluence.company.local/pages/viewpage.action?pageId=123456", first.url());
        assertEquals(7, first.version());
        assertEquals("Анна Петрова", first.author());
        assertEquals("2024-02-01T12:00:00.000+0300", first.lastModified());

        assertTrue(server.lastRequest().query().contains("cql="), server.lastRequest().query());
    }

    @Test
    void appendsSpaceFilterToCql() {
        server.respond("/rest/api/content/search", 200, TestSupport.fixture("confluence/search-response.json"));

        client.search("type = page", "BA", 0, 10);

        String query = server.lastRequest().query();
        assertTrue(query.contains("space"), query);
        assertTrue(query.contains("BA"), query);
    }

    @Test
    void returnsPageWithMarkdownContent() {
        server.respond("/rest/api/content/123456", 200, TestSupport.fixture("confluence/page-response.json"));

        ConfluencePage page = client.getPage("123456", true, false);

        assertEquals("123456", page.pageId());
        assertEquals("Требования к личному кабинету", page.title());
        assertEquals("BA", page.spaceKey());
        assertEquals("Business Analysis", page.spaceName());
        assertEquals(7, page.version());
        assertEquals("Анна Петрова", page.author());
        assertEquals("markdown", page.contentFormat());
        assertFalse(page.truncated());

        String markdown = page.contentMarkdown();
        assertTrue(markdown.contains("# Требования"), markdown);
        assertTrue(markdown.contains("**личный кабинет**"), markdown);
        assertTrue(markdown.contains("- Просмотр профиля"), markdown);
        assertTrue(markdown.contains("| Функция | Приоритет |"), markdown);
        assertTrue(markdown.contains("[Ссылка на спецификацию](https://example.local/spec)"), markdown);
        assertTrue(markdown.contains("```"), markdown);

        assertNotNull(page.xhtml());
        assertTrue(page.xhtml().contains("ac:structured-macro"), page.xhtml());

        assertEquals(2, page.ancestors().size());
        assertEquals("123400", page.ancestors().get(0).pageId());
        assertEquals("https://confluence.company.local/pages/viewpage.action?pageId=123400",
                page.ancestors().get(0).url());
    }

    @Test
    void omitsAncestorsWhenNotRequested() {
        server.respond("/rest/api/content/123456", 200, TestSupport.fixture("confluence/page-response.json"));

        ConfluencePage page = client.getPage("123456", false, false);

        assertEquals(null, page.ancestors());
        assertEquals(null, page.children());
        assertFalse(server.lastRequest().query().contains("ancestors"), server.lastRequest().query());
    }

    @Test
    void includesChildrenWhenRequested() {
        server.respond("/rest/api/content/123456", 200, TestSupport.fixture("confluence/page-response.json"));
        server.respond("/rest/api/content/123456/child/page", 200,
                TestSupport.fixture("confluence/children-response.json"));

        ConfluencePage page = client.getPage("123456", false, true);

        assertEquals(2, page.children().size());
        assertEquals("123458", page.children().get(0).pageId());
        assertEquals("Дочерняя страница 1", page.children().get(0).title());
    }

    @Test
    void truncatesLargeContent() {
        String bigXhtml = "<p>" + "слово ".repeat(500) + "</p>";
        server.respond("/rest/api/content/1", 200,
                "{\"id\":\"1\",\"title\":\"Big\",\"body\":{\"storage\":{\"value\":\"" + bigXhtml.replace("\"", "\\\"") + "\"}}}");

        ConfluenceClient smallLimitsClient = new ConfluenceClient(
                TestSupport.httpClient(server.baseUrl(),
                        com.company.fas.mcp.common.exception.AtlassianService.CONFLUENCE),
                new ConfluenceEndpoints("v1"),
                new com.company.fas.mcp.config.Limits(50, 200, 10 * 1024 * 1024, 100, 3, 200, 0,
                        java.time.Duration.ofSeconds(1)));

        ConfluencePage page = smallLimitsClient.getPage("1", false, false);

        assertTrue(page.truncated());
        assertTrue(page.contentMarkdown().contains("усечено"), page.contentMarkdown());
        assertTrue(page.contentMarkdown().length() < 400, "length=" + page.contentMarkdown().length());
    }

    @Test
    void returnsChildrenWithPagination() {
        server.respond("/rest/api/content/123456/child/page", 200,
                TestSupport.fixture("confluence/children-response.json"));

        PageResult<ConfluenceChildPage> page = client.getChildren("123456", 0, 2);

        assertEquals(2, page.items().size());
        assertEquals(1, page.items().get(0).level());
        assertTrue(page.hasMore());
    }

    @Test
    void returnsCommentsAsMarkdown() {
        server.respond("/rest/api/content/123456/child/comment", 200,
                TestSupport.fixture("confluence/comments-response.json"));

        PageResult<ConfluenceComment> page = client.getComments("123456", 0, 1);

        assertEquals(1, page.items().size());
        ConfluenceComment comment = page.items().get(0);
        assertEquals("Иван Иванов", comment.author());
        assertEquals("2024-02-02T10:00:00.000+0300", comment.created());
        assertTrue(comment.body().contains("**важный**"), comment.body());
    }

    @Test
    void returnsSpaces() {
        server.respond("/rest/api/space", 200, TestSupport.fixture("confluence/spaces-response.json"));

        PageResult<ConfluenceSpace> page = client.getSpaces(0, 2);

        assertEquals(2, page.items().size());
        assertEquals("BA", page.items().get(0).spaceKey());
        assertEquals("Business Analysis", page.items().get(0).name());
        assertEquals("Пространство бизнес-анализа", page.items().get(0).description());
        assertEquals("global", page.items().get(0).type());
        assertEquals("123300", page.items().get(0).homepageId());
    }

    @Test
    void mapsPageNotFound() {
        server.respond("/rest/api/content/999", 404,
                "{\"statusCode\":404,\"message\":\"No content found with id 999\"}");

        FasMcpException exception = assertThrows(FasMcpException.class,
                () -> client.getPage("999", false, false));

        assertEquals(ErrorCode.CONFLUENCE_RESOURCE_NOT_FOUND, exception.errorCode());
        assertTrue(exception.getMessage().contains("No content found with id 999"), exception.getMessage());
    }

    @Test
    void mapsInvalidJson() {
        server.respond("/rest/api/space", 200, "not-json");

        FasMcpException exception = assertThrows(FasMcpException.class, () -> client.getSpaces(0, 10));
        assertEquals(ErrorCode.CONFLUENCE_INVALID_RESPONSE, exception.errorCode());
    }

    @Test
    void neverUsesCloudApiPaths() {
        server.respond("/rest/api/content/search", 200, TestSupport.fixture("confluence/search-response.json"));

        client.search("type = page", null, 0, 10);

        List<String> paths = server.requests().stream().map(MockAtlassianServer.RecordedRequest::path).toList();
        assertTrue(paths.stream().allMatch(path -> path.startsWith("/rest/api/")), paths.toString());
    }
}
