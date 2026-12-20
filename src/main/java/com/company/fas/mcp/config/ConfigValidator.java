package com.company.fas.mcp.config;

import com.company.fas.mcp.common.auth.SecretString;
import com.company.fas.mcp.common.http.HttpSettings;
import com.company.fas.mcp.common.http.ProxySettings;
import com.company.fas.mcp.common.http.SslSettings;
import com.company.fas.mcp.common.util.DurationParser;
import com.company.fas.mcp.confluence.ConfluenceConfig;
import com.company.fas.mcp.jira.JiraConfig;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Validates {@link ServerProperties} and converts them into a {@link ResolvedConfig}.
 * All configuration problems are collected and reported together.
 */
public final class ConfigValidator {

    private static final Set<String> LOG_LEVELS = Set.of("TRACE", "DEBUG", "INFO", "WARN", "ERROR");
    private static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofSeconds(30);

    private ConfigValidator() {
    }

    public static ResolvedConfig validate(ServerProperties properties, Map<String, String> unresolved) {
        return validate(properties, unresolved, false);
    }

    public static ResolvedConfig validate(ServerProperties properties, Map<String, String> unresolved,
                                          boolean allowNoModules) {
        List<String> errors = new ArrayList<>();

        Optional<JiraConfig> jira = buildJira(properties.jiraOrDefault(), unresolved, errors);
        Optional<ConfluenceConfig> confluence = buildConfluence(properties.confluenceOrDefault(), unresolved, errors);

        if (!allowNoModules && jira.isEmpty() && confluence.isEmpty() && errors.isEmpty()) {
            errors.add("Не включён ни один модуль. Установите jira.enabled=true и/или confluence.enabled=true.");
        }

        ServerProperties.HttpSection httpSection = properties.httpOrDefault();
        HttpSettings http = buildHttpSettings(httpSection, properties.limitsOrDefault(), errors);
        Limits limits = buildLimits(properties.limitsOrDefault(), errors);
        LoggingConfig logging = buildLogging(properties.loggingOrDefault(), errors);

        if (!errors.isEmpty()) {
            StringBuilder message = new StringBuilder("Ошибки конфигурации:");
            for (String error : errors) {
                message.append("\n  - ").append(error);
            }
            throw new ConfigException(message.toString());
        }

        return new ResolvedConfig(properties.serverOrDefault(), jira, confluence, http, limits, logging);
    }

    private static Optional<JiraConfig> buildJira(ServerProperties.JiraSection section, Map<String, String> unresolved,
                                                  List<String> errors) {
        if (!section.enabledOrDefault()) {
            return Optional.empty();
        }
        int before = errors.size();
        URI baseUrl = parseBaseUrl("jira.base-url", section.baseUrlRaw(), errors);
        String pat = section.patRaw();
        if (pat.isBlank()) {
            String variable = unresolved.get("jira.pat");
            errors.add(variable != null
                    ? "jira.pat: не задано значение PAT (переменная окружения " + variable + " не установлена)"
                    : "jira.pat: не задан персональный токен доступа (PAT)");
        }
        String apiVersion = normalizeJiraApiVersion(section.apiVersionOrDefault(), errors);
        Duration timeout = parseDuration("jira.timeout", section.timeoutOrDefault(), DEFAULT_REQUEST_TIMEOUT, errors);
        if (errors.size() > before) {
            return Optional.empty();
        }
        return Optional.of(new JiraConfig(baseUrl, apiVersion, SecretString.of(pat), timeout));
    }

    /**
     * A disabled module must not produce configuration errors.
     */
    private static Optional<ConfluenceConfig> buildConfluence(ServerProperties.ConfluenceSection section,
                                                             Map<String, String> unresolved, List<String> errors) {
        if (!section.enabledOrDefault()) {
            return Optional.empty();
        }
        int before = errors.size();
        URI baseUrl = parseBaseUrl("confluence.base-url", section.baseUrlRaw(), errors);
        String pat = section.patRaw();
        if (pat.isBlank()) {
            String variable = unresolved.get("confluence.pat");
            errors.add(variable != null
                    ? "confluence.pat: не задано значение PAT (переменная окружения " + variable + " не установлена)"
                    : "confluence.pat: не задан персональный токен доступа (PAT)");
        }
        String apiVersion = normalizeConfluenceApiVersion(section.apiVersionOrDefault(), errors);
        Duration timeout = parseDuration("confluence.timeout", section.timeoutOrDefault(), DEFAULT_REQUEST_TIMEOUT, errors);
        if (errors.size() > before) {
            return Optional.empty();
        }
        return Optional.of(new ConfluenceConfig(baseUrl, apiVersion, SecretString.of(pat), timeout));
    }

    private static HttpSettings buildHttpSettings(ServerProperties.HttpSection httpSection,
                                                  ServerProperties.LimitsSection limitsSection, List<String> errors) {
        Duration connectTimeout = parseDuration("http.connect-timeout", httpSection.connectTimeoutOrDefault(),
                DEFAULT_CONNECT_TIMEOUT, errors);

        ServerProperties.ProxySection proxySection = httpSection.proxyOrDefault();
        ProxySettings proxy = ProxySettings.disabled();
        if (proxySection.enabledOrDefault()) {
            String host = proxySection.hostRaw();
            int port = proxySection.portOrDefault();
            if (host.isBlank()) {
                errors.add("http.proxy.host: не задан адрес прокси-сервера");
            }
            if (port < 1 || port > 65535) {
                errors.add("http.proxy.port: порт должен быть в диапазоне 1..65535, получено " + port);
            }
            proxy = new ProxySettings(true, host, port, proxySection.usernameRaw(), proxySection.passwordRaw());
        }

        ServerProperties.SslSection sslSection = httpSection.sslOrDefault();
        String trustStore = sslSection.trustStoreRaw();
        String caCertificate = sslSection.caCertificateRaw();
        if (!trustStore.isBlank() && !Files.isReadable(Path.of(trustStore))) {
            errors.add("http.ssl.trust-store: файл не найден или недоступен для чтения: " + trustStore);
        }
        if (!caCertificate.isBlank() && !Files.isReadable(Path.of(caCertificate))) {
            errors.add("http.ssl.ca-certificate: файл не найден или недоступен для чтения: " + caCertificate);
        }
        SslSettings ssl = new SslSettings(trustStore, sslSection.trustStorePasswordRaw(), caCertificate);

        int maxResponseBytes = limitsSection.maxResponseBytesOrDefault();
        Duration maxRetryWait = parseDuration("limits.max-retry-wait", limitsSection.maxRetryWaitOrDefault(),
                Duration.ofSeconds(10), errors);

        return new HttpSettings(connectTimeout, DEFAULT_REQUEST_TIMEOUT, maxResponseBytes,
                limitsSection.maxRetriesOrDefault(), maxRetryWait, proxy, ssl);
    }

    private static Limits buildLimits(ServerProperties.LimitsSection section, List<String> errors) {
        int defaultPageSize = section.defaultPageSizeOrDefault();
        int maxPageSize = section.maxPageSizeOrDefault();
        int maxResponseBytes = section.maxResponseBytesOrDefault();
        int maxPageContentChars = section.maxPageContentCharsOrDefault();
        int maxTreeDepth = section.maxTreeDepthOrDefault();
        int maxTreeNodes = section.maxTreeNodesOrDefault();
        int maxRetries = section.maxRetriesOrDefault();
        Duration maxRetryWait = parseDuration("limits.max-retry-wait", section.maxRetryWaitOrDefault(),
                Duration.ofSeconds(10), errors);

        if (defaultPageSize < 1 || defaultPageSize > 500) {
            errors.add("limits.default-page-size: должно быть в диапазоне 1..500, получено " + defaultPageSize);
        }
        if (maxPageSize < defaultPageSize || maxPageSize > 1000) {
            errors.add("limits.max-page-size: должно быть в диапазоне " + defaultPageSize + "..1000, получено " + maxPageSize);
        }
        if (maxResponseBytes < 1024) {
            errors.add("limits.max-response-bytes: должно быть не меньше 1024, получено " + maxResponseBytes);
        }
        if (maxPageContentChars < 100) {
            errors.add("limits.max-page-content-chars: должно быть не меньше 100, получено " + maxPageContentChars);
        }
        if (maxTreeDepth < 1 || maxTreeDepth > 10) {
            errors.add("limits.max-tree-depth: должно быть в диапазоне 1..10, получено " + maxTreeDepth);
        }
        if (maxTreeNodes < 1 || maxTreeNodes > 5000) {
            errors.add("limits.max-tree-nodes: должно быть в диапазоне 1..5000, получено " + maxTreeNodes);
        }
        if (maxRetries < 0 || maxRetries > 10) {
            errors.add("limits.max-retries: должно быть в диапазоне 0..10, получено " + maxRetries);
        }

        return new Limits(defaultPageSize, maxPageSize, maxResponseBytes, maxPageContentChars,
                maxTreeDepth, maxTreeNodes, maxRetries, maxRetryWait);
    }

    private static LoggingConfig buildLogging(ServerProperties.LoggingSection section, List<String> errors) {
        String level = section.levelOrDefault().toUpperCase(Locale.ROOT);
        if (!LOG_LEVELS.contains(level)) {
            errors.add("logging.level: недопустимый уровень '" + section.levelOrDefault()
                    + "'. Допустимые значения: TRACE, DEBUG, INFO, WARN, ERROR");
        }
        return new LoggingConfig(level, section.maskSecretsOrDefault(), section.fileRaw());
    }

    private static URI parseBaseUrl(String key, String value, List<String> errors) {
        if (value.isBlank()) {
            errors.add(key + ": обязательный параметр не задан (например, https://jira.company.local)");
            return null;
        }
        try {
            URI uri = URI.create(value);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!scheme.equals("http") && !scheme.equals("https")) {
                errors.add(key + ": поддерживаются только схемы http и https, получено '" + value + "'");
                return null;
            }
            if (uri.getHost() == null || uri.getHost().isBlank()) {
                errors.add(key + ": не удалось определить хост в адресе '" + value + "'");
                return null;
            }
            return uri;
        } catch (IllegalArgumentException e) {
            errors.add(key + ": некорректный URL '" + value + "'");
            return null;
        }
    }

    private static String normalizeJiraApiVersion(String value, List<String> errors) {
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "auto" -> "auto";
            case "v2", "2" -> "v2";
            case "v3", "3" -> "v3";
            default -> {
                errors.add("jira.api-version: недопустимое значение '" + value + "'. Допустимые: auto, v2, v3");
                yield "v2";
            }
        };
    }

    private static String normalizeConfluenceApiVersion(String value, List<String> errors) {
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "auto" -> "auto";
            case "v1", "1" -> "v1";
            default -> {
                errors.add("confluence.api-version: недопустимое значение '" + value + "'. Допустимые: auto, v1");
                yield "v1";
            }
        };
    }

    private static Duration parseDuration(String key, String value, Duration defaultValue, List<String> errors) {
        try {
            Duration parsed = DurationParser.parse(value, defaultValue);
            if (parsed.isZero() || parsed.isNegative()) {
                errors.add(key + ": длительность должна быть положительной, получено '" + value + "'");
                return defaultValue;
            }
            return parsed;
        } catch (IllegalArgumentException e) {
            errors.add(key + ": " + e.getMessage());
            return defaultValue;
        }
    }
}
