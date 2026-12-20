package com.company.fas.mcp.confluence;

import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.exception.ErrorCode;
import com.company.fas.mcp.common.http.HttpResult;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.common.model.PageResult;
import com.company.fas.mcp.common.util.Json;
import com.company.fas.mcp.confluence.model.ConfluenceChildPage;
import com.company.fas.mcp.confluence.model.ConfluenceComment;
import com.company.fas.mcp.confluence.model.ConfluencePage;
import com.company.fas.mcp.confluence.model.ConfluencePageRef;
import com.company.fas.mcp.confluence.model.ConfluencePageSummary;
import com.company.fas.mcp.confluence.model.ConfluenceSpace;
import com.company.fas.mcp.config.Limits;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only client for Confluence Data Center REST API v1.
 */
public final class ConfluenceClient {

    private static final Logger log = LoggerFactory.getLogger(ConfluenceClient.class);

    private static final String PAGE_SUMMARY_EXPAND = "version,space,history.lastUpdated";
    private static final String PAGE_BODY_EXPAND = "body.storage,version,space,history.lastUpdated";

    private final ReadOnlyHttpClient httpClient;
    private final ConfluenceEndpoints endpoints;
    private final Limits limits;

    public ConfluenceClient(ReadOnlyHttpClient httpClient, ConfluenceEndpoints endpoints, Limits limits) {
        this.httpClient = httpClient;
        this.endpoints = endpoints;
        this.limits = limits;
    }

    /**
     * CQL search. A {@code space_key} filter is appended when provided.
     */
    public PageResult<ConfluencePageSummary> search(String cql, String spaceKey, int start, int limit) {
        String effectiveCql = cql;
        if (spaceKey != null && !spaceKey.isBlank()) {
            effectiveCql = "space = \"" + spaceKey.trim() + "\" AND (" + cql + ")";
        }
        Map<String, String> query = new LinkedHashMap<>();
        query.put("cql", effectiveCql);
        query.put("start", String.valueOf(start));
        query.put("limit", String.valueOf(limit));
        query.put("expand", PAGE_SUMMARY_EXPAND);

        JsonNode root = readJson(httpClient.get(endpoints.contentSearch(), query));
        JsonNode results = root.path("results");
        List<ConfluencePageSummary> pages = new ArrayList<>();
        for (JsonNode node : results) {
            pages.add(toSummary(node));
        }
        int returnedStart = root.path("start").asInt(start);
        Integer totalSize = root.hasNonNull("totalSize") ? root.get("totalSize").asInt() : null;
        boolean hasMore;
        if (totalSize != null) {
            hasMore = returnedStart + pages.size() < totalSize;
        } else {
            hasMore = root.path("_links").hasNonNull("next") || pages.size() == limit;
        }
        return PageResult.of(pages, returnedStart, limit, totalSize, hasMore);
    }

    /**
     * Page with Markdown content, optional ancestors and children.
     */
    public ConfluencePage getPage(String pageId, boolean includeAncestors, boolean includeChildren) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("expand", includeAncestors ? PAGE_BODY_EXPAND + ",ancestors" : PAGE_BODY_EXPAND);
        JsonNode root = readJson(httpClient.get(endpoints.content(pageId), query));

        String rawXhtml = root.path("body").path("storage").path("value").asText("");
        String markdown = ConfluenceStorageConverter.toMarkdown(rawXhtml);
        boolean truncated = markdown.length() > limits.maxPageContentChars();
        if (truncated) {
            markdown = markdown.substring(0, limits.maxPageContentChars())
                    + "\n\n_... содержимое страницы усечено (лимит limits.max-page-content-chars)_";
        }

        List<ConfluencePageRef> ancestors = includeAncestors ? readAncestors(root) : null;
        List<ConfluencePageRef> children = includeChildren ? loadChildren(pageId, limits.maxTreeNodes()) : null;

        JsonNode space = root.path("space");
        JsonNode version = root.path("version");
        return new ConfluencePage(
                text(root, "id"),
                text(root, "title"),
                text(space, "key"),
                text(space, "name"),
                webUrl(root),
                version.hasNonNull("number") ? version.get("number").asInt() : null,
                authorName(version),
                lastModified(version),
                text(root, "status"),
                "markdown",
                markdown,
                rawXhtml.isBlank() ? null : rawXhtml,
                truncated,
                ancestors,
                children);
    }

    /**
     * Direct children of a page (one level, no recursion).
     */
    public PageResult<ConfluenceChildPage> getChildren(String pageId, int start, int limit) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("start", String.valueOf(start));
        query.put("limit", String.valueOf(limit));
        query.put("expand", PAGE_SUMMARY_EXPAND);
        JsonNode root = readJson(httpClient.get(endpoints.childPages(pageId), query));

        List<ConfluenceChildPage> children = new ArrayList<>();
        for (JsonNode node : root.path("results")) {
            children.add(new ConfluenceChildPage(text(node, "id"), text(node, "title"), webUrl(node),
                    text(node, "status"), 1));
        }
        Integer total = root.hasNonNull("size") && root.path("_links").hasNonNull("next")
                ? null
                : start + children.size();
        boolean hasMore = root.path("_links").hasNonNull("next");
        return PageResult.of(children, start, limit, total, hasMore);
    }

    public PageResult<ConfluenceComment> getComments(String pageId, int start, int limit) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("start", String.valueOf(start));
        query.put("limit", String.valueOf(limit));
        query.put("expand", "body.view,history");
        JsonNode root = readJson(httpClient.get(endpoints.childComments(pageId), query));

        List<ConfluenceComment> comments = new ArrayList<>();
        for (JsonNode node : root.path("results")) {
            comments.add(new ConfluenceComment(
                    text(node, "id"),
                    authorName(node.path("history")),
                    lastModified(node.path("history")),
                    ConfluenceStorageConverter.toMarkdown(node.path("body").path("view").path("value").asText(""))));
        }
        boolean hasMore = root.path("_links").hasNonNull("next");
        return PageResult.of(comments, start, limit, null, hasMore);
    }

    /**
     * Spaces visible to the authenticated user.
     */
    public PageResult<ConfluenceSpace> getSpaces(int start, int limit) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("start", String.valueOf(start));
        query.put("limit", String.valueOf(limit));
        query.put("expand", "description.plain,homepage");
        JsonNode root = readJson(httpClient.get(endpoints.spaces(), query));

        List<ConfluenceSpace> spaces = new ArrayList<>();
        for (JsonNode node : root.path("results")) {
            JsonNode description = node.path("description");
            String descriptionText = text(description.path("plain"), "value");
            if (descriptionText == null) {
                descriptionText = text(description.path("view"), "value");
            }
            JsonNode homepage = node.path("homepage");
            spaces.add(new ConfluenceSpace(
                    text(node, "key"),
                    text(node, "name"),
                    descriptionText,
                    text(node, "type"),
                    homepage.hasNonNull("id") ? homepage.get("id").asText() : null));
        }
        boolean hasMore = root.path("_links").hasNonNull("next");
        Integer total = root.hasNonNull("size") && !hasMore ? start + spaces.size() : null;
        return PageResult.of(spaces, start, limit, total, hasMore);
    }

    /**
     * Reads the ancestor chain returned by {@code expand=ancestors}, limited by {@code limits.max-tree-depth}.
     */
    private List<ConfluencePageRef> readAncestors(JsonNode pageNode) {
        String base = text(pageNode.path("_links"), "base");
        List<ConfluencePageRef> ancestors = new ArrayList<>();
        for (JsonNode node : pageNode.path("ancestors")) {
            if (ancestors.size() >= limits.maxTreeDepth()) {
                break;
            }
            ancestors.add(new ConfluencePageRef(text(node, "id"), text(node, "title"), webUrl(node, base),
                    text(node, "status")));
        }
        return ancestors;
    }

    private List<ConfluencePageRef> loadChildren(String pageId, int maxNodes) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("limit", String.valueOf(Math.min(maxNodes, limits.maxPageSize())));
        query.put("expand", PAGE_SUMMARY_EXPAND);
        JsonNode root = readJson(httpClient.get(endpoints.childPages(pageId), query));
        String base = text(root.path("_links"), "base");
        List<ConfluencePageRef> children = new ArrayList<>();
        for (JsonNode node : root.path("results")) {
            if (children.size() >= maxNodes) {
                break;
            }
            children.add(new ConfluencePageRef(text(node, "id"), text(node, "title"), webUrl(node, base),
                    text(node, "status")));
        }
        return children;
    }

    private ConfluencePageSummary toSummary(JsonNode node) {
        JsonNode space = node.path("space");
        JsonNode version = node.path("version");
        return new ConfluencePageSummary(
                text(node, "id"),
                text(node, "title"),
                text(space, "key"),
                text(space, "name"),
                webUrl(node),
                text(node, "status"),
                version.hasNonNull("number") ? version.get("number").asInt() : null,
                lastModified(version),
                authorName(version));
    }

    private JsonNode readJson(HttpResult result) {
        try {
            return Json.MAPPER.readTree(result.body());
        } catch (Exception e) {
            throw new FasMcpException(ErrorCode.CONFLUENCE_INVALID_RESPONSE,
                    "Confluence вернула ответ в неожиданном формате (некорректный JSON).", e);
        }
    }

    private static String webUrl(JsonNode node) {
        return webUrl(node, null);
    }

    /**
     * Builds an absolute page URL. Nested results (ancestors, children) usually omit
     * {@code _links.base}, so the base of the enclosing page is used as a fallback.
     */
    private static String webUrl(JsonNode node, String fallbackBase) {
        String url = text(node.path("_links"), "webui");
        if (url == null) {
            return null;
        }
        if (url.startsWith("http://") || url.startsWith("https://")) {
            return url;
        }
        String base = text(node.path("_links"), "base");
        if (base == null) {
            base = fallbackBase;
        }
        if (base == null || base.isBlank()) {
            return url;
        }
        return base.endsWith("/") ? base.substring(0, base.length() - 1) + url : base + url;
    }

    private static String authorName(JsonNode container) {
        for (String field : new String[]{"by", "createdBy"}) {
            JsonNode by = container.path(field);
            if (!by.isMissingNode() && !by.isNull()) {
                String displayName = text(by, "displayName");
                if (displayName != null) {
                    return displayName;
                }
                String username = text(by, "username");
                if (username != null) {
                    return username;
                }
            }
        }
        return null;
    }

    private static String lastModified(JsonNode container) {
        for (String field : new String[]{"when", "lastUpdated", "createdDate"}) {
            String value = text(container, field);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private static String text(JsonNode node, String field) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (value.isTextual()) {
            String text = value.asText();
            return text.isBlank() ? null : text;
        }
        if (value.isNumber() || value.isBoolean()) {
            return value.asText();
        }
        return null;
    }
}
