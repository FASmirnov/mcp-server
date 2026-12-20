package com.company.fas.mcp.bitbucket.cloud;

import com.company.fas.mcp.bitbucket.BitbucketApi;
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
 * Read-only client for the Bitbucket Cloud REST API ({@code /2.0}).
 * Only GET requests are issued. Pagination is page-based ({@code pagelen}/{@code page}
 * parameters, {@code next} link and {@code size} in the response).
 *
 * <p>Cloud naming: "projects" of the shared {@link BitbucketApi} contract are
 * <em>workspaces</em>, and {@code project_key} arguments carry the workspace slug.
 */
public final class BitbucketCloudClient implements BitbucketApi {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final ReadOnlyHttpClient httpClient;
    private final BitbucketCloudEndpoints endpoints = new BitbucketCloudEndpoints();

    public BitbucketCloudClient(ReadOnlyHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    @Override
    public PageResult<Map<String, Object>> projects(int start, int limit) {
        return page(httpClient.get(endpoints.workspaces(), pageQuery(start, limit)), start, limit);
    }

    @Override
    public PageResult<Map<String, Object>> repositories(String projectKey, int start, int limit) {
        return page(httpClient.get(endpoints.repositories(projectKey), pageQuery(start, limit)), start, limit);
    }

    @Override
    public PageResult<Map<String, Object>> pullRequests(String projectKey, String repoSlug,
                                                        String state, int start, int limit) {
        Map<String, String> query = pageQuery(start, limit);
        query.put("state", state == null || state.isBlank() ? "OPEN" : state.trim().toUpperCase(Locale.ROOT));
        query.put("sort", "-updated_on");
        return page(httpClient.get(endpoints.pullRequests(projectKey, repoSlug), query), start, limit);
    }

    @Override
    public Map<String, Object> pullRequest(String projectKey, String repoSlug, long id) {
        return toMap(readJson(httpClient.get(endpoints.pullRequest(projectKey, repoSlug, id))));
    }

    @Override
    public PageResult<Map<String, Object>> pullRequestComments(String projectKey, String repoSlug,
                                                               long id, int start, int limit) {
        return page(httpClient.get(endpoints.pullRequestComments(projectKey, repoSlug, id),
                pageQuery(start, limit)), start, limit);
    }

    @Override
    public PageResult<Map<String, Object>> commits(String projectKey, String repoSlug, int start, int limit) {
        return page(httpClient.get(endpoints.commits(projectKey, repoSlug), pageQuery(start, limit)), start, limit);
    }

    private PageResult<Map<String, Object>> page(HttpResult result, int start, int limit) {
        JsonNode root = readJson(result);
        List<Map<String, Object>> items = new ArrayList<>();
        for (JsonNode node : root.path("values")) {
            items.add(toMap(node));
        }
        int size = root.path("size").asInt(-1);
        boolean hasMore = root.path("next").isTextual() && !root.path("next").asText().isBlank();
        return PageResult.of(items, start, limit, size >= 0 ? size : null, hasMore);
    }

    private static Map<String, String> pageQuery(int start, int limit) {
        Map<String, String> query = new LinkedHashMap<>();
        int page = Math.max(1, start / Math.max(1, limit) + 1);
        query.put("pagelen", String.valueOf(limit));
        query.put("page", String.valueOf(page));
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
