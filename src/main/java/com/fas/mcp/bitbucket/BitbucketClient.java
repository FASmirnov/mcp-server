package com.company.fas.mcp.bitbucket;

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
import java.util.Map;

/**
 * Read-only client for the Bitbucket Data Center / Server REST API ({@code /rest/api/1.0}).
 * Only GET requests are issued.
 */
public final class BitbucketClient implements BitbucketApi {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final ReadOnlyHttpClient httpClient;
    private final BitbucketEndpoints endpoints = new BitbucketEndpoints();

    public BitbucketClient(ReadOnlyHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    @Override
    public PageResult<Map<String, Object>> projects(int start, int limit) {
        return page(httpClient.get(endpoints.projects(), pageQuery(start, limit)));
    }

    @Override
    public PageResult<Map<String, Object>> repositories(String projectKey, int start, int limit) {
        return page(httpClient.get(endpoints.projectRepos(projectKey), pageQuery(start, limit)));
    }

    @Override
    public PageResult<Map<String, Object>> pullRequests(String projectKey, String repoSlug,
                                                        String state, int start, int limit) {
        Map<String, String> query = pageQuery(start, limit);
        query.put("state", state == null || state.isBlank() ? "OPEN" : state.trim().toUpperCase(java.util.Locale.ROOT));
        query.put("order", "NEWEST");
        query.put("withAttributes", "false");
        return page(httpClient.get(endpoints.pullRequests(projectKey, repoSlug), query));
    }

    @Override
    public Map<String, Object> pullRequest(String projectKey, String repoSlug, long id) {
        return toMap(readJson(httpClient.get(endpoints.pullRequest(projectKey, repoSlug, id))));
    }

    /**
     * Pull request comments. The activities feed mixes comments with other events, so each
     * returned page is filtered to {@code COMMENTED} activities; a page may therefore contain
     * fewer items than requested.
     */
    @Override
    public PageResult<Map<String, Object>> pullRequestComments(String projectKey, String repoSlug,
                                                               long id, int start, int limit) {
        HttpResult result = httpClient.get(endpoints.pullRequestActivities(projectKey, repoSlug, id),
                pageQuery(start, limit));
        JsonNode root = readJson(result);
        List<Map<String, Object>> comments = new ArrayList<>();
        for (JsonNode activity : root.path("values")) {
            if (!"COMMENTED".equalsIgnoreCase(activity.path("action").asText())) {
                continue;
            }
            JsonNode comment = activity.path("comment");
            if (comment.isObject()) {
                comments.add(toMap(comment));
            }
        }
        int returnedStart = root.path("start").asInt(start);
        int size = root.path("size").asInt(-1);
        return PageResult.of(comments, returnedStart, limit, size >= 0 ? size : null,
                !root.path("isLastPage").asBoolean(true));
    }

    @Override
    public PageResult<Map<String, Object>> commits(String projectKey, String repoSlug, int start, int limit) {
        Map<String, String> query = pageQuery(start, limit);
        query.put("merges", "include");
        return page(httpClient.get(endpoints.commits(projectKey, repoSlug), query));
    }

    private PageResult<Map<String, Object>> page(HttpResult result) {
        JsonNode root = readJson(result);
        List<Map<String, Object>> items = new ArrayList<>();
        for (JsonNode node : root.path("values")) {
            items.add(toMap(node));
        }
        int returnedStart = root.path("start").asInt(0);
        int limit = root.path("limit").asInt(items.size());
        int size = root.path("size").asInt(-1);
        return PageResult.of(items, returnedStart, limit, size >= 0 ? size : null,
                !root.path("isLastPage").asBoolean(true));
    }

    private static Map<String, String> pageQuery(int start, int limit) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("start", String.valueOf(start));
        query.put("limit", String.valueOf(limit));
        return query;
    }

    private JsonNode readJson(HttpResult result) {
        try {
            return Json.MAPPER.readTree(result.body());
        } catch (Exception e) {
            throw new FasMcpException(ErrorCode.BITBUCKET_INVALID_RESPONSE,
                    "Bitbucket вернул ответ в неожиданном формате (некорректный JSON).", e);
        }
    }

    private static Map<String, Object> toMap(JsonNode node) {
        return Json.MAPPER.convertValue(node, MAP_TYPE);
    }
}
