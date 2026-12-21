package com.company.fas.mcp.jira;

import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.exception.ErrorCode;
import com.company.fas.mcp.common.http.HttpResult;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.common.model.PageResult;
import com.company.fas.mcp.common.util.Json;
import com.company.fas.mcp.jira.model.JiraComment;
import com.company.fas.mcp.jira.model.JiraIssue;
import com.company.fas.mcp.jira.model.JiraIssueDetails;
import com.company.fas.mcp.jira.model.JiraIssueLink;
import com.company.fas.mcp.jira.model.JiraProject;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only client for Jira Data Center REST API.
 *
 * <p>Only GET requests are issued; all endpoints live in {@link JiraEndpoints}.
 */
public final class JiraClient {

    private static final Logger log = LoggerFactory.getLogger(JiraClient.class);

    /** Fields always requested for search results. */
    private static final List<String> DEFAULT_SEARCH_FIELDS = List.of(
            "summary", "description", "status", "priority", "issuetype", "assignee", "reporter",
            "created", "updated", "project", "labels", "components", "fixVersions");

    private final ReadOnlyHttpClient httpClient;
    private final JiraApiVersionResolver versionResolver;
    private final boolean cloud;
    private volatile JiraEndpoints endpoints;
    private volatile Map<String, String> fieldNames;

    public JiraClient(ReadOnlyHttpClient httpClient, JiraApiVersionResolver versionResolver) {
        this(httpClient, versionResolver, false);
    }

    public JiraClient(ReadOnlyHttpClient httpClient, JiraApiVersionResolver versionResolver, boolean cloud) {
        this.httpClient = httpClient;
        this.versionResolver = versionResolver;
        this.cloud = cloud;
    }

    public JiraEndpoints endpoints() {
        JiraEndpoints current = endpoints;
        if (current == null) {
            synchronized (this) {
                if (endpoints == null) {
                    endpoints = new JiraEndpoints(versionResolver.resolve(), cloud);
                }
                current = endpoints;
            }
        }
        return current;
    }

    /**
     * JQL search with pagination.
     */
    public PageResult<JiraIssue> search(String jql, int startAt, int maxResults, List<String> requestedFields) {
        List<String> fields = new ArrayList<>(DEFAULT_SEARCH_FIELDS);
        if (requestedFields != null) {
            for (String field : requestedFields) {
                if (!fields.contains(field)) {
                    fields.add(field);
                }
            }
        }

        Map<String, String> query = new LinkedHashMap<>();
        query.put("jql", jql);
        query.put("startAt", String.valueOf(startAt));
        query.put("maxResults", String.valueOf(maxResults));
        query.put("fields", String.join(",", fields));

        JsonNode root = readJson(httpClient.get(endpoints().search(), query));
        List<JiraIssue> issues = new ArrayList<>();
        for (JsonNode node : root.path("issues")) {
            issues.add(JiraIssueMapper.toIssue(node, fields));
        }
        int returnedStart = root.path("startAt").asInt(startAt);
        int total = root.hasNonNull("total") ? root.get("total").asInt() : -1;
        boolean hasMore = total >= 0
                ? returnedStart + issues.size() < total
                : issues.size() == maxResults;
        return PageResult.of(issues, returnedStart, maxResults, total >= 0 ? total : null, hasMore);
    }

    /**
     * Full issue with links, sub-tasks, parent and custom fields.
     */
    public JiraIssueDetails getIssue(String issueKey, List<String> extraFields) {
        List<String> fields = new ArrayList<>(List.of(
                "summary", "description", "status", "priority", "issuetype", "assignee", "reporter", "creator",
                "created", "updated", "duedate", "project", "labels", "components", "fixVersions", "versions",
                "resolution", "environment", "parent", "subtasks", "issuelinks"));
        if (extraFields != null) {
            for (String field : extraFields) {
                if (!fields.contains(field)) {
                    fields.add(field);
                }
            }
        }

        Map<String, String> query = new LinkedHashMap<>();
        query.put("fields", String.join(",", fields));
        JsonNode root = readJson(httpClient.get(endpoints().issue(issueKey), query));

        Map<String, String> names = fieldNames();
        return JiraIssueMapper.toIssueDetails(root, names);
    }

    public PageResult<JiraComment> getComments(String issueKey, int startAt, int maxResults) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("startAt", String.valueOf(startAt));
        query.put("maxResults", String.valueOf(maxResults));
        JsonNode root = readJson(httpClient.get(endpoints().issueComments(issueKey), query));

        List<JiraComment> comments = new ArrayList<>();
        for (JsonNode node : root.path("comments")) {
            comments.add(JiraIssueMapper.toComment(node));
        }
        int total = root.hasNonNull("total") ? root.get("total").asInt() : -1;
        boolean hasMore = total >= 0 ? startAt + comments.size() < total : comments.size() == maxResults;
        return PageResult.of(comments, startAt, maxResults, total >= 0 ? total : null, hasMore);
    }

    public List<JiraIssueLink> getLinks(String issueKey) {
        Map<String, String> query = Map.of("fields", "issuelinks");
        JsonNode root = readJson(httpClient.get(endpoints().issue(issueKey), query));
        return JiraIssueMapper.toLinks(root);
    }

    /**
     * Projects visible to the authenticated user ({@code GET /project} returns only permitted projects).
     */
    public List<JiraProject> getProjects() {
        JsonNode root = readJson(httpClient.get(endpoints().projects(), Map.of()));
        List<JiraProject> projects = new ArrayList<>();
        for (JsonNode node : root) {
            projects.add(JiraIssueMapper.toProject(node));
        }
        return projects;
    }

    /**
     * Custom field id -> name mapping, cached for the process lifetime.
     */
    public Map<String, String> fieldNames() {
        Map<String, String> current = fieldNames;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (fieldNames == null) {
                try {
                    JsonNode root = readJson(httpClient.get(endpoints().fields(), Map.of()));
                    fieldNames = JiraIssueMapper.toFieldNames(root);
                } catch (FasMcpException e) {
                    log.debug("Jira field metadata is not available: {}", e.toAgentMessage());
                    fieldNames = Map.of();
                }
            }
            return fieldNames;
        }
    }

    private JsonNode readJson(HttpResult result) {
        try {
            return Json.MAPPER.readTree(result.body());
        } catch (Exception e) {
            throw new FasMcpException(ErrorCode.JIRA_INVALID_RESPONSE,
                    "Jira вернула ответ в неожиданном формате (некорректный JSON).", e);
        }
    }
}
