package com.company.fas.mcp.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Loads YAML configuration, resolves {@code ${VAR}} placeholders and applies
 * {@code FAS_MCP_*} environment overrides (legacy {@code ATLASSIAN_MCP_*} names are still honoured).
 */
public final class ConfigLoader {

    public static final String ENV_CONFIG = "FAS_MCP_CONFIG";
    public static final String LEGACY_ENV_CONFIG = "ATLASSIAN_MCP_CONFIG";
    public static final String SYS_CONFIG = "fas.mcp.config";
    public static final String LEGACY_SYS_CONFIG = "atlassian.mcp.config";
    public static final String ENV_PREFIX = "FAS_MCP_";
    public static final String LEGACY_ENV_PREFIX = "ATLASSIAN_MCP_";

    private static final Pattern PLACEHOLDER =
            Pattern.compile("\\$\\{([A-Za-z_][A-Za-z0-9_]*)(?::-([^}]*))?\\}");

    /**
     * Every configuration key that can be overridden with an environment variable.
     * For example {@code jira.base-url} is overridden by {@code FAS_MCP_JIRA_BASE_URL}.
     */
    static final List<String> KNOWN_PATHS = List.of(
            "server.name", "server.version",
            "jira.enabled", "jira.base-url", "jira.api-version", "jira.pat", "jira.timeout",
            "confluence.enabled", "confluence.base-url", "confluence.api-version", "confluence.pat", "confluence.timeout",
            "http.connect-timeout",
            "http.proxy.enabled", "http.proxy.host", "http.proxy.port", "http.proxy.username", "http.proxy.password",
            "http.ssl.trust-store", "http.ssl.trust-store-password", "http.ssl.ca-certificate",
            "limits.default-page-size", "limits.max-page-size", "limits.max-response-bytes",
            "limits.max-page-content-chars", "limits.max-tree-depth", "limits.max-tree-nodes",
            "limits.max-retries", "limits.max-retry-wait",
            "logging.level", "logging.mask-secrets", "logging.file");

    private ConfigLoader() {
    }

    /**
     * Result of loading: raw properties plus placeholders that could not be resolved from the environment.
     */
    public record LoadResult(ServerProperties properties, Map<String, String> unresolvedPlaceholders) {
    }

    public static LoadResult load(Path explicitPath) {
        return load(explicitPath, System.getenv(), toStringMap(System.getProperties()));
    }

    private static Map<String, String> toStringMap(java.util.Properties properties) {
        Map<String, String> result = new LinkedHashMap<>();
        for (String name : properties.stringPropertyNames()) {
            result.put(name, properties.getProperty(name));
        }
        return result;
    }

    public static LoadResult load(Path explicitPath, Map<String, String> environment, Map<String, String> systemProperties) {
        Path configPath = resolveConfigPath(explicitPath, environment, systemProperties);
        Map<String, Object> tree = readYaml(configPath);

        Map<String, String> unresolved = new LinkedHashMap<>();
        resolvePlaceholders(tree, "", environment, systemProperties, unresolved);
        applyEnvironmentOverrides(tree, environment, unresolved);

        ServerProperties properties = convert(tree, configPath);
        return new LoadResult(properties, unresolved);
    }

    /**
     * Searches for the configuration file in the well-known locations.
     */
    public static Path resolveConfigPath(Path explicitPath, Map<String, String> environment,
                                         Map<String, String> systemProperties) {
        if (explicitPath != null) {
            if (!Files.isRegularFile(explicitPath)) {
                throw new ConfigException("Файл конфигурации не найден: " + explicitPath.toAbsolutePath());
            }
            return explicitPath;
        }

        String fromEnv = firstNonBlank(environment, ENV_CONFIG, LEGACY_ENV_CONFIG);
        if (fromEnv != null) {
            Path path = Path.of(fromEnv);
            if (!Files.isRegularFile(path)) {
                throw new ConfigException("Файл конфигурации из переменной окружения не найден: " + path.toAbsolutePath());
            }
            return path;
        }

        String fromSystemProperty = firstNonBlank(systemProperties, SYS_CONFIG, LEGACY_SYS_CONFIG);
        if (fromSystemProperty != null) {
            Path path = Path.of(fromSystemProperty);
            if (!Files.isRegularFile(path)) {
                throw new ConfigException("Файл конфигурации из системного свойства не найден: " + path.toAbsolutePath());
            }
            return path;
        }

        List<Path> candidates = candidatePaths();
        for (Path candidate : candidates) {
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }

        StringBuilder message = new StringBuilder("Файл конфигурации не найден. Укажите его одним из способов:\n")
                .append("  - параметр запуска --config <path>\n")
                .append("  - переменная окружения ").append(ENV_CONFIG).append("\n")
                .append("  - системное свойство -D").append(SYS_CONFIG).append("=<path>\n")
                .append("  - или разместите файл в одном из мест: ");
        for (int i = 0; i < candidates.size(); i++) {
            message.append(i > 0 ? ", " : "").append(candidates.get(i).toAbsolutePath());
        }
        throw new ConfigException(message.toString());
    }

    /**
     * Returns the configuration path that would be used, without throwing when the file is absent.
     * An explicitly requested path is returned even if it does not exist so callers can still
     * surface the normal "file not found" error from {@link #load(Path)}.
     */
    public static Optional<Path> findConfigFile(Path explicitPath) {
        if (explicitPath != null) {
            return Optional.of(explicitPath);
        }
        String fromEnv = firstNonBlank(System.getenv(), ENV_CONFIG, LEGACY_ENV_CONFIG);
        if (fromEnv != null) {
            return Optional.of(Path.of(fromEnv));
        }
        String fromSystemProperty = firstNonBlank(toStringMap(System.getProperties()), SYS_CONFIG, LEGACY_SYS_CONFIG);
        if (fromSystemProperty != null) {
            return Optional.of(Path.of(fromSystemProperty));
        }
        for (Path candidate : candidatePaths()) {
            if (Files.isRegularFile(candidate)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    private static List<Path> candidatePaths() {
        List<Path> candidates = new ArrayList<>();
        candidates.add(Path.of("config", "application.yml"));
        candidates.add(Path.of("application.yml"));
        String userHome = System.getProperty("user.home");
        if (userHome != null && !userHome.isBlank()) {
            candidates.add(Path.of(userHome, ".fas-mcp", "application.yml"));
        }
        return candidates;
    }

    private static String firstNonBlank(Map<String, String> values, String... names) {
        for (String name : names) {
            String value = values.get(name);
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    private static Map<String, Object> readYaml(Path configPath) {
        YAMLMapper yamlMapper = new YAMLMapper();
        try {
            String content = Files.readString(configPath);
            if (content.isBlank()) {
                return new LinkedHashMap<>();
            }
            Map<String, Object> tree = yamlMapper.readValue(content, new TypeReference<LinkedHashMap<String, Object>>() {
            });
            return tree == null ? new LinkedHashMap<>() : tree;
        } catch (IOException e) {
            String reason = e.getMessage() != null ? e.getMessage() : "неизвестная ошибка";
            throw new ConfigException("Не удалось прочитать YAML-конфигурацию " + configPath.toAbsolutePath() + ": " + reason, e);
        }
    }

    @SuppressWarnings("unchecked")
    private static void resolvePlaceholders(Object node, String path, Map<String, String> environment,
                                            Map<String, String> systemProperties, Map<String, String> unresolved) {
        if (node instanceof Map<?, ?> rawMap) {
            Map<String, Object> map = (Map<String, Object>) rawMap;
            for (Map.Entry<String, Object> entry : map.entrySet()) {
                String key = entry.getKey();
                String childPath = path.isEmpty() ? key : path + "." + key;
                Object value = entry.getValue();
                if (value instanceof String text) {
                    entry.setValue(resolveString(text, childPath, environment, systemProperties, unresolved));
                } else {
                    resolvePlaceholders(value, childPath, environment, systemProperties, unresolved);
                }
            }
        } else if (node instanceof List<?> rawList) {
            List<Object> list = (List<Object>) rawList;
            for (int i = 0; i < list.size(); i++) {
                Object value = list.get(i);
                if (value instanceof String text) {
                    list.set(i, resolveString(text, path + "[" + i + "]", environment, systemProperties, unresolved));
                } else {
                    resolvePlaceholders(value, path + "[" + i + "]", environment, systemProperties, unresolved);
                }
            }
        }
    }

    private static String resolveString(String text, String path, Map<String, String> environment,
                                        Map<String, String> systemProperties, Map<String, String> unresolved) {
        Matcher matcher = PLACEHOLDER.matcher(text);
        StringBuilder result = new StringBuilder();
        boolean found = false;
        while (matcher.find()) {
            found = true;
            String variable = matcher.group(1);
            String defaultValue = matcher.group(2);
            String value = lookup(variable, environment, systemProperties);
            if (value != null) {
                matcher.appendReplacement(result, Matcher.quoteReplacement(value));
            } else if (defaultValue != null) {
                matcher.appendReplacement(result, Matcher.quoteReplacement(defaultValue));
            } else {
                unresolved.put(path, variable);
                matcher.appendReplacement(result, "");
            }
        }
        if (!found) {
            return text;
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static String lookup(String variable, Map<String, String> environment, Map<String, String> systemProperties) {
        String value = environment.get(variable);
        if (value == null) {
            value = systemProperties.get(variable);
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    private static void applyEnvironmentOverrides(Map<String, Object> tree, Map<String, String> environment,
                                                  Map<String, String> unresolved) {
        for (String path : KNOWN_PATHS) {
            String suffix = path.toUpperCase().replace('.', '_').replace('-', '_');
            String value = environment.get(ENV_PREFIX + suffix);
            if (value == null) {
                value = environment.get(LEGACY_ENV_PREFIX + suffix);
            }
            if (value == null) {
                continue;
            }
            String[] parts = path.split("\\.");
            Map<String, Object> current = tree;
            for (int i = 0; i < parts.length - 1; i++) {
                Object next = current.get(parts[i]);
                if (!(next instanceof Map)) {
                    next = new LinkedHashMap<String, Object>();
                    current.put(parts[i], next);
                }
                current = (Map<String, Object>) next;
            }
            current.put(parts[parts.length - 1], value);
            unresolved.remove(path);
        }
    }

    private static ServerProperties convert(Map<String, Object> tree, Path configPath) {
        JsonMapper mapper = JsonMapper.builder()
                .propertyNamingStrategy(PropertyNamingStrategies.KEBAB_CASE)
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
        try {
            return mapper.convertValue(tree, ServerProperties.class);
        } catch (IllegalArgumentException e) {
            Throwable cause = e.getCause();
            if (cause instanceof UnrecognizedPropertyException unrecognized) {
                String field = unrecognized.getPropertyName();
                String path = unrecognized.getPath().stream()
                        .map(ref -> ref.getFieldName() != null ? ref.getFieldName() : "[" + ref.getIndex() + "]")
                        .reduce((a, b) -> a + "." + b).orElse("");
                throw new ConfigException("Неизвестный параметр конфигурации '" + field + "'"
                        + (path.isEmpty() ? "" : " в секции '" + path + "'")
                        + " (файл " + configPath.toAbsolutePath() + "). Проверьте написание параметра.", e);
            }
            if (cause instanceof InvalidFormatException invalid) {
                String field = invalid.getPath().stream()
                        .map(ref -> ref.getFieldName() != null ? ref.getFieldName() : "[" + ref.getIndex() + "]")
                        .reduce((a, b) -> a + "." + b).orElse("?");
                throw new ConfigException("Некорректное значение параметра '" + field + "': "
                        + invalid.getValue() + " (файл " + configPath.toAbsolutePath() + ").", e);
            }
            throw new ConfigException("Некорректная конфигурация " + configPath.toAbsolutePath() + ": " + e.getMessage(), e);
        }
    }
}
