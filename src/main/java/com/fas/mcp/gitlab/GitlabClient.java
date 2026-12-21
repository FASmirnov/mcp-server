package com.company.fas.mcp.gitlab;

import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.exception.ErrorCode;
import com.company.fas.mcp.common.http.HttpResult;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.common.model.PageResult;
import com.company.fas.mcp.common.util.Json;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Read-only client for the GitLab REST API v4 (gitlab.com and self-hosted).
 * Only GET requests are issued. Pagination is page-based and driven by the
 * {@code X-Next-Page} / {@code X-Total} response headers.
 */
public final class GitlabClient {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final ReadOnlyHttpClient httpClient;
    private final GitlabEndpoints endpoints = new GitlabEndpoints();

    public GitlabClient(ReadOnlyHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    public PageResult<Map<String, Object>> projects(int page, int perPage) {
        Map<String, String> query = baseQuery(page, perPage);
        query.put("membership", "true");
        query.put("simple", "true");
        query.put("order_by", "last_activity_at");
        query.put("sort", "desc");
        return page(httpClient.get(endpoints.projects(), query), page, perPage);
    }

    public PageResult<Map<String, Object>> issues(String projectId, String state, int page, int perPage) {
        Map<String, String> query = baseQuery(page, perPage);
        query.put("state", state == null || state.isBlank() ? "opened" : state.trim().toLowerCase(Locale.ROOT));
        query.put("scope", "all");
        query.put("order_by", "updated_at");
        query.put("sort", "desc");
        return page(httpClient.get(endpoints.issues(projectId), query), page, perPage);
    }

    public Map<String, Object> issue(String projectId, long iid) {
        return toMap(readJson(httpClient.get(endpoints.issue(projectId, iid))));
    }

    public PageResult<Map<String, Object>> issueNotes(String projectId, long iid, int page, int perPage) {
        Map<String, String> query = baseQuery(page, perPage);
        query.put("sort", "asc");
        query.put("order_by", "created_at");
        return page(httpClient.get(endpoints.issueNotes(projectId, iid), query), page, perPage);
    }

    public PageResult<Map<String, Object>> mergeRequests(String projectId, String state, int page, int perPage) {
        Map<String, String> query = baseQuery(page, perPage);
        query.put("state", state == null || state.isBlank() ? "opened" : state.trim().toLowerCase(Locale.ROOT));
        query.put("order_by", "updated_at");
        query.put("sort", "desc");
        return page(httpClient.get(endpoints.mergeRequests(projectId), query), page, perPage);
    }

    public Map<String, Object> mergeRequest(String projectId, long iid) {
        return toMap(readJson(httpClient.get(endpoints.mergeRequest(projectId, iid))));
    }

    private PageResult<Map<String, Object>> page(HttpResult result, int page, int perPage) {
        JsonNode root = readJson(result);
        List<Map<String, Object>> items = new ArrayList<>();
        if (root.isArray()) {
            for (JsonNode node : root) {
                items.add(toMap(node));
            }
        }
        String nextPage = result.header("X-Next-Page");
        boolean hasMore = nextPage != null && !nextPage.isBlank();
        Integer total = null;
        String totalHeader = result.header("X-Total");
        if (totalHeader != null && !totalHeader.isBlank()) {
            try {
                total = Integer.parseInt(totalHeader.trim());
            } catch (NumberFormatException ignored) {
                // header absent or unexpected format
            }
        }
        return PageResult.of(items, (page - 1) * perPage, perPage, total, hasMore);
    }

    private static Map<String, String> baseQuery(int page, int perPage) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("page", String.valueOf(Math.max(1, page)));
        query.put("per_page", String.valueOf(perPage));
        return query;
    }

    private JsonNode readJson(HttpResult result) {
        try {
            return Json.MAPPER.readTree(result.body());
        } catch (Exception e) {
            throw new FasMcpException(ErrorCode.GITLAB_INVALID_RESPONSE,
                    "GitLab вернул ответ в неожиданном формате (некорректный JSON).", e);
        }
    }

    private static Map<String, Object> toMap(JsonNode node) {
        return Json.MAPPER.convertValue(node, MAP_TYPE);
    }
}
