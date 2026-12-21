package com.company.fas.mcp.common.exception;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Maps Atlassian HTTP statuses and transport failures to {@link FasMcpException}
 * with service-specific codes and agent-friendly messages.
 */
public final class HttpErrorMapper {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int MAX_DETAIL_LENGTH = 300;

    private HttpErrorMapper() {
    }

    /**
     * Maps a non-successful HTTP response of Jira or Confluence.
     *
     * @param service          target service
     * @param status           HTTP status code
     * @param body             response body (may be {@code null})
     * @param retryAfterHeader raw {@code Retry-After} header value (may be {@code null})
     */
    public static FasMcpException mapHttpError(AtlassianService service, int status, String body,
                                                     String retryAfterHeader) {
        ErrorCode code = codeForStatus(service, status);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("http_status", status);

        StringBuilder message = new StringBuilder(baseMessage(code));

        if (status == 429) {
            Long retryAfter = RetryAfterParser.parseSeconds(retryAfterHeader);
            if (retryAfter != null) {
                details.put("retry_after_seconds", retryAfter);
                message.append(" Повторите попытку через ").append(retryAfter).append(" с.");
            }
        }

        if (status == 400 || status == 404) {
            String serverDetail = extractServerDetail(service, body);
            if (!serverDetail.isEmpty()) {
                message.append(" Детали: ").append(serverDetail);
            }
        }

        return new FasMcpException(code, message.toString(), details);
    }

    public static ErrorCode codeForStatus(AtlassianService service, int status) {
        try {
            return ErrorCode.valueOf(service.codePrefix() + "_" + suffixForStatus(status));
        } catch (IllegalArgumentException e) {
            // Defensive: a status suffix without a matching ErrorCode must never escape as
            // an unexpected exception type — fall back to the generic bad-request code.
            return ErrorCode.valueOf(service.codePrefix() + "_BAD_REQUEST");
        }
    }

    private static String suffixForStatus(int status) {
        return switch (status) {
            case 400 -> "BAD_REQUEST";
            case 401 -> "AUTHENTICATION_FAILED";
            case 403 -> "ACCESS_DENIED";
            case 404 -> "RESOURCE_NOT_FOUND";
            case 429 -> "RATE_LIMITED";
            case 500 -> "SERVER_ERROR";
            case 502, 503, 504 -> "SERVICE_UNAVAILABLE";
            default -> {
                if (status >= 500) {
                    yield "SERVER_ERROR";
                }
                if (status == 408) {
                    yield "TIMEOUT";
                }
                yield "BAD_REQUEST";
            }
        };
    }

    public static String baseMessage(ErrorCode code) {
        String name = code.name();
        if (name.startsWith("BITBUCKET_") || name.startsWith("GITLAB_")) {
            return genericServiceMessage(code);
        }
        return switch (code) {
            case JIRA_AUTHENTICATION_FAILED ->
                    "Не удалось выполнить авторизацию в Jira. Проверьте PAT и его срок действия.";
            case JIRA_ACCESS_DENIED -> "Пользователь не имеет доступа к запрашиваемому ресурсу Jira.";
            case JIRA_BAD_REQUEST -> "Некорректный запрос к Jira. Проверьте параметры запроса.";
            case JIRA_ISSUE_NOT_FOUND -> "Задача Jira не найдена или недоступна пользователю.";
            case JIRA_RESOURCE_NOT_FOUND -> "Ресурс Jira не найден или недоступен пользователю.";
            case JIRA_RATE_LIMITED -> "Превышен лимит запросов к Jira. Повторите попытку позже.";
            case JIRA_SERVER_ERROR -> "Внутренняя ошибка Jira. Повторите попытку позже.";
            case JIRA_SERVICE_UNAVAILABLE -> "Сервис Jira временно недоступен. Повторите попытку позже.";
            case JIRA_TIMEOUT -> "Превышено время ожидания ответа от Jira.";
            case JIRA_DNS_ERROR ->
                    "Не удалось разрешить имя хоста Jira. Проверьте адрес сервера и настройки DNS.";
            case JIRA_CONNECTION_FAILED ->
                    "Не удалось установить соединение с Jira. Проверьте адрес сервера и сетевую доступность.";
            case JIRA_SSL_ERROR ->
                    "Ошибка SSL/TLS при подключении к Jira. Проверьте доверие к сертификату сервера.";
            case JIRA_NETWORK_ERROR -> "Сетевая ошибка при обращении к Jira.";
            case JIRA_INVALID_RESPONSE -> "Jira вернула ответ в неожиданном формате.";

            case CONFLUENCE_AUTHENTICATION_FAILED ->
                    "Не удалось выполнить авторизацию в Confluence. Проверьте PAT и его срок действия.";
            case CONFLUENCE_ACCESS_DENIED -> "Пользователь не имеет доступа к запрашиваемому ресурсу Confluence.";
            case CONFLUENCE_BAD_REQUEST -> "Некорректный запрос к Confluence. Проверьте параметры запроса.";
            case CONFLUENCE_PAGE_NOT_FOUND -> "Страница не найдена или недоступна пользователю.";
            case CONFLUENCE_RESOURCE_NOT_FOUND -> "Ресурс Confluence не найден или недоступен пользователю.";
            case CONFLUENCE_RATE_LIMITED -> "Превышен лимит запросов к Confluence. Повторите попытку позже.";
            case CONFLUENCE_SERVER_ERROR -> "Внутренняя ошибка Confluence. Повторите попытку позже.";
            case CONFLUENCE_SERVICE_UNAVAILABLE -> "Сервис Confluence временно недоступен. Повторите попытку позже.";
            case CONFLUENCE_TIMEOUT -> "Превышено время ожидания ответа от Confluence.";
            case CONFLUENCE_DNS_ERROR ->
                    "Не удалось разрешить имя хоста Confluence. Проверьте адрес сервера и настройки DNS.";
            case CONFLUENCE_CONNECTION_FAILED ->
                    "Не удалось установить соединение с Confluence. Проверьте адрес сервера и сетевую доступность.";
            case CONFLUENCE_SSL_ERROR ->
                    "Ошибка SSL/TLS при подключении к Confluence. Проверьте доверие к сертификату сервера.";
            case CONFLUENCE_NETWORK_ERROR -> "Сетевая ошибка при обращении к Confluence.";
            case CONFLUENCE_INVALID_RESPONSE -> "Confluence вернула ответ в неожиданном формате.";

            default -> "Внутренняя ошибка сервера.";
        };
    }

    /**
     * Message for services without hand-written texts (Bitbucket, GitLab). Mirrors the
     * Jira/Confluence wording with the product display name substituted.
     */
    private static String genericServiceMessage(ErrorCode code) {
        String name = code.name();
        String service = name.startsWith("BITBUCKET_") ? "Bitbucket" : "GitLab";
        String suffix = name.substring(name.indexOf('_') + 1);
        return switch (suffix) {
            case "AUTHENTICATION_FAILED" ->
                    "Не удалось выполнить авторизацию в " + service + ". Проверьте токен и его срок действия.";
            case "ACCESS_DENIED" -> "Пользователь не имеет доступа к запрашиваемому ресурсу " + service + ".";
            case "BAD_REQUEST" -> "Некорректный запрос к " + service + ". Проверьте параметры запроса.";
            case "RESOURCE_NOT_FOUND" -> "Ресурс " + service + " не найден или недоступен пользователю.";
            case "RATE_LIMITED" -> "Превышен лимит запросов к " + service + ". Повторите попытку позже.";
            case "SERVER_ERROR" -> "Внутренняя ошибка " + service + ". Повторите попытку позже.";
            case "SERVICE_UNAVAILABLE" -> "Сервис " + service + " временно недоступен. Повторите попытку позже.";
            case "TIMEOUT" -> "Превышено время ожидания ответа от " + service + ".";
            case "DNS_ERROR" ->
                    "Не удалось разрешить имя хоста " + service + ". Проверьте адрес сервера и настройки DNS.";
            case "CONNECTION_FAILED" ->
                    "Не удалось установить соединение с " + service + ". Проверьте адрес сервера и сетевую доступность.";
            case "SSL_ERROR" ->
                    "Ошибка SSL/TLS при подключении к " + service + ". Проверьте доверие к сертификату сервера.";
            case "NETWORK_ERROR" -> "Сетевая ошибка при обращении к " + service + ".";
            case "INVALID_RESPONSE" -> service + " вернул(а) ответ в неожиданном формате.";
            default -> "Внутренняя ошибка сервера.";
        };
    }

    /**
     * Extracts a short human-readable explanation from an Atlassian error body.
     * Jira uses {@code {"errorMessages":[...],"errors":{...}}}, Confluence uses {@code {"message":"..."}}.
     */
    static String extractServerDetail(AtlassianService service, String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        try {
            JsonNode root = MAPPER.readTree(body);
            JsonNode errorMessages = root.get("errorMessages");
            if (errorMessages != null && errorMessages.isArray()) {
                errorMessages.forEach(node -> {
                    if (node.isTextual() && !node.asText().isBlank()) {
                        parts.add(node.asText());
                    }
                });
            }
            JsonNode errors = root.get("errors");
            if (errors != null && errors.isObject()) {
                errors.fields().forEachRemaining(entry -> {
                    if (entry.getValue().isTextual() && !entry.getValue().asText().isBlank()) {
                        parts.add(entry.getKey() + ": " + entry.getValue().asText());
                    }
                });
            }
            JsonNode message = root.get("message");
            if (parts.isEmpty() && message != null && message.isTextual() && !message.asText().isBlank()) {
                parts.add(message.asText());
            }
        } catch (Exception ignored) {
            // Non-JSON error body: fall back to a short plain-text excerpt below.
        }
        if (parts.isEmpty()) {
            String plain = body.replaceAll("\\s+", " ").trim();
            if (plain.startsWith("<")) {
                return "";
            }
            parts.add(plain);
        }
        String joined = String.join("; ", parts).replaceAll("\\s+", " ").trim();
        if (joined.length() > MAX_DETAIL_LENGTH) {
            joined = joined.substring(0, MAX_DETAIL_LENGTH) + "...";
        }
        return joined;
    }
}
