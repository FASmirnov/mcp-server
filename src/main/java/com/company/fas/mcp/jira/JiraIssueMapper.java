package com.company.fas.mcp.jira;

import com.company.fas.mcp.jira.model.JiraComment;
import com.company.fas.mcp.jira.model.JiraCustomField;
import com.company.fas.mcp.jira.model.JiraIssue;
import com.company.fas.mcp.jira.model.JiraIssueDetails;
import com.company.fas.mcp.jira.model.JiraIssueLink;
import com.company.fas.mcp.jira.model.JiraIssueRef;
import com.company.fas.mcp.jira.model.JiraProject;
import com.company.fas.mcp.jira.model.JiraProjectRef;
import com.company.fas.mcp.jira.model.JiraUser;
import com.company.fas.mcp.jira.model.NamedRef;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Maps Jira REST JSON payloads into the tool result models.
 * Every field is optional: missing values become {@code null} and are omitted from the output.
 */
public final class JiraIssueMapper {

    /**
     * Fields requested by default; used to detect additionally requested fields.
     */
    static final Set<String> DEFAULT_SEARCH_FIELDS = Set.of(
            "summary", "description", "status", "priority", "issuetype", "assignee", "reporter",
            "created", "updated", "project", "labels", "components", "fixVersions");

    private JiraIssueMapper() {
    }

    public static JiraIssue toIssue(JsonNode issueNode, List<String> requestedFields) {
        JsonNode fields = issueNode.path("fields");
        Map<String, Object> additional = new LinkedHashMap<>();
        if (requestedFields != null) {
            for (String name : requestedFields) {
                if (!DEFAULT_SEARCH_FIELDS.contains(name) && fields.has(name) && !fields.get(name).isNull()) {
                    additional.put(name, fields.get(name));
                }
            }
        }
        return new JiraIssue(
                text(issueNode, "key"),
                text(fields, "summary"),
                text(fields, "description"),
                namedRef(fields.path("status")),
                namedRef(fields.path("priority")),
                namedRef(fields.path("issuetype")),
                user(fields.path("assignee")),
                user(fields.path("reporter")),
                text(fields, "created"),
                text(fields, "updated"),
                projectRef(fields.path("project")),
                stringList(fields.path("labels")),
                nameList(fields.path("components")),
                nameList(fields.path("fixVersions")),
                additional.isEmpty() ? null : additional);
    }

    public static JiraIssueDetails toIssueDetails(JsonNode issueNode, Map<String, String> fieldNames) {
        JsonNode fields = issueNode.path("fields");
        List<JiraCustomField> customFields = new ArrayList<>();
        Iterator<Map.Entry<String, JsonNode>> iterator = fields.fields();
        while (iterator.hasNext()) {
            Map.Entry<String, JsonNode> entry = iterator.next();
            String key = entry.getKey();
            JsonNode value = entry.getValue();
            if (!key.startsWith("customfield_") || value == null || value.isMissingNode() || value.isNull()) {
                continue;
            }
            if (value.isContainerNode() && value.isEmpty()) {
                // Empty containers ({} / []) carry no information for the agent.
                continue;
            }
            String name = fieldNames != null ? fieldNames.get(key) : null;
            customFields.add(new JiraCustomField(key, name != null ? name : key, value));
        }
        // Custom fields that were explicitly requested but absent in the response are skipped
        // because Jira omits empty fields from the payload.

        List<JiraIssueRef> subtasks = new ArrayList<>();
        for (JsonNode subtask : fields.path("subtasks")) {
            subtasks.add(issueRef(subtask));
        }

        return new JiraIssueDetails(
                text(issueNode, "key"),
                text(fields, "summary"),
                text(fields, "description"),
                namedRef(fields.path("status")),
                namedRef(fields.path("priority")),
                namedRef(fields.path("issuetype")),
                user(fields.path("assignee")),
                user(fields.path("reporter")),
                user(fields.path("creator")),
                text(fields, "created"),
                text(fields, "updated"),
                text(fields, "duedate"),
                projectRef(fields.path("project")),
                stringList(fields.path("labels")),
                nameList(fields.path("components")),
                nameList(fields.path("fixVersions")),
                nameList(fields.path("versions")),
                namedRef(fields.path("resolution")),
                text(fields, "environment"),
                issueRef(fields.path("parent")),
                subtasks,
                toLinks(issueNode),
                customFields);
    }

    public static List<JiraIssueLink> toLinks(JsonNode issueNode) {
        List<JiraIssueLink> links = new ArrayList<>();
        for (JsonNode link : issueNode.path("fields").path("issuelinks")) {
            JsonNode type = link.path("type");
            String typeName = text(type, "name");
            JsonNode outward = link.get("outwardIssue");
            JsonNode inward = link.get("inwardIssue");
            if (outward != null && !outward.isNull()) {
                links.add(new JiraIssueLink(typeName, "outward", text(type, "outward"),
                        text(outward, "key"), summaryOf(outward), statusOf(outward)));
            }
            if (inward != null && !inward.isNull()) {
                links.add(new JiraIssueLink(typeName, "inward", text(type, "inward"),
                        text(inward, "key"), summaryOf(inward), statusOf(inward)));
            }
        }
        return links;
    }

    public static JiraComment toComment(JsonNode commentNode) {
        JsonNode author = commentNode.path("author");
        if (author.isMissingNode() || author.isNull()) {
            author = commentNode.path("updateAuthor");
        }
        return new JiraComment(
                text(commentNode, "id"),
                user(author),
                text(commentNode, "created"),
                text(commentNode, "updated"),
                text(commentNode, "body"));
    }

    public static JiraProject toProject(JsonNode projectNode) {
        return new JiraProject(
                text(projectNode, "id"),
                text(projectNode, "key"),
                text(projectNode, "name"),
                text(projectNode, "description"),
                text(projectNode, "projectTypeKey"),
                user(projectNode.path("lead")));
    }

    /**
     * Loads {@code /rest/api/{version}/field} into an id -> name map (custom fields only).
     */
    public static Map<String, String> toFieldNames(JsonNode fieldsNode) {
        Map<String, String> names = new LinkedHashMap<>();
        if (fieldsNode == null || !fieldsNode.isArray()) {
            return names;
        }
        for (JsonNode field : fieldsNode) {
            String id = text(field, "id");
            String name = text(field, "name");
            if (id != null && name != null) {
                names.put(id, name);
            }
        }
        return names;
    }

    private static JiraIssueRef issueRef(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        JsonNode fields = node.path("fields");
        return new JiraIssueRef(text(node, "key"), text(fields, "summary"), namedRef(fields.path("status")));
    }

    private static String summaryOf(JsonNode issueNode) {
        JsonNode fields = issueNode.path("fields");
        return fields.isMissingNode() ? null : text(fields, "summary");
    }

    private static String statusOf(JsonNode issueNode) {
        JsonNode fields = issueNode.path("fields");
        return fields.isMissingNode() ? null : text(fields.path("status"), "name");
    }

    static NamedRef namedRef(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String id = text(node, "id");
        String name = text(node, "name");
        if (id == null && name == null) {
            return null;
        }
        return new NamedRef(id, name);
    }

    static JiraUser user(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String name = text(node, "name");
        String displayName = text(node, "displayName");
        String email = text(node, "emailAddress");
        if (name == null && displayName == null && email == null) {
            return null;
        }
        return new JiraUser(name, displayName, email);
    }

    static JiraProjectRef projectRef(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String key = text(node, "key");
        String name = text(node, "name");
        if (key == null && name == null) {
            return null;
        }
        return new JiraProjectRef(key, name);
    }

    static List<String> stringList(JsonNode node) {
        List<String> values = new ArrayList<>();
        if (node == null || !node.isArray()) {
            return values;
        }
        for (JsonNode item : node) {
            String value = item.isTextual() ? item.asText() : null;
            if (value != null && !value.isBlank()) {
                values.add(value);
            }
        }
        return values;
    }

    static List<String> nameList(JsonNode node) {
        List<String> values = new ArrayList<>();
        if (node == null || !node.isArray()) {
            return values;
        }
        for (JsonNode item : node) {
            String name = item.isTextual() ? item.asText() : text(item, "name");
            if (name != null && !name.isBlank()) {
                values.add(name);
            }
        }
        return values;
    }

    static String text(JsonNode node, String field) {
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
        if (value.isObject()) {
            // Jira Cloud returns ADF documents ({"type":"doc","content":[...]}) for text fields.
            return adfText(value);
        }
        return null;
    }

    /**
     * Extracts plain text from an ADF (Atlassian Document Format) node by concatenating
     * every {@code text} leaf. Marks, links and layout nodes are flattened.
     */
    private static String adfText(JsonNode node) {
        StringBuilder sb = new StringBuilder();
        collectAdfText(node, sb);
        String text = sb.toString().replaceAll("\\s+", " ").trim();
        return text.isEmpty() ? null : text;
    }

    private static void collectAdfText(JsonNode node, StringBuilder sb) {
        if (node == null) {
            return;
        }
        if (node.isTextual()) {
            sb.append(node.asText());
            return;
        }
        if (node.isObject()) {
            JsonNode text = node.get("text");
            if (text != null && text.isTextual()) {
                sb.append(text.asText());
            }
            JsonNode content = node.get("content");
            if (content != null && content.isArray()) {
                for (JsonNode child : content) {
                    collectAdfText(child, sb);
                    sb.append(' ');
                }
            }
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                collectAdfText(child, sb);
            }
        }
    }

}
