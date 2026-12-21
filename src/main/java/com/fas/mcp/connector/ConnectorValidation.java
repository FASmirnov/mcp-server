package com.company.fas.mcp.connector;

import com.company.fas.mcp.common.auth.AuthProvider;
import com.company.fas.mcp.common.auth.SecretString;
import com.company.fas.mcp.config.ConfigException;

import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;

/**
 * Shared validation and auth helpers for connector factories.
 */
public final class ConnectorValidation {

    private ConnectorValidation() {
    }

    public static void validateBase(ConnectorInstance instance, Set<String> apiVersions,
                                    Set<AuthMethod> authMethods, Duration defaultTimeout) {
        requireBaseUrl(instance);
        if (apiVersions != null && !apiVersions.isEmpty()) {
            String apiVersion = instance.apiVersion() == null ? "" : instance.apiVersion().trim().toLowerCase(Locale.ROOT);
            if (!apiVersions.contains(apiVersion)) {
                throw new ConfigException("api-version: допустимые значения: " + String.join(", ", apiVersions));
            }
        }
        if (authMethods != null && !authMethods.isEmpty() && !authMethods.contains(instance.authMethod())) {
            throw new ConfigException("Метод авторизации не поддерживается этим коннектором.");
        }
        Duration timeout = instance.timeout() == null ? defaultTimeout : instance.timeout();
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new ConfigException("timeout: длительность должна быть положительной.");
        }
        if (instance.authMethod() == AuthMethod.USERNAME_PASSWORD) {
            requireUsername(instance);
        }
    }

    public static URI requireBaseUrl(ConnectorInstance instance) {
        URI baseUrl = instance.baseUrl();
        if (baseUrl == null) {
            throw new ConfigException("base-url: обязательный параметр не задан.");
        }
        String scheme = baseUrl.getScheme() == null ? "" : baseUrl.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new ConfigException("base-url: поддерживаются только схемы http и https.");
        }
        if (baseUrl.getHost() == null || baseUrl.getHost().isBlank()) {
            throw new ConfigException("base-url: не удалось определить хост.");
        }
        return baseUrl;
    }

    public static void requireUsername(ConnectorInstance instance) {
        if (instance.username() == null || instance.username().isBlank()) {
            throw new ConfigException("username: для авторизации логин/пароль требуется логин.");
        }
    }

    public static boolean isCloud(ConnectorInstance instance) {
        return "cloud".equals(instance.deployment() == null ? "" : instance.deployment().trim());
    }

    public static void validateDeployment(ConnectorInstance instance, Set<String> allowed) {
        String deployment = instance.deployment() == null ? "" : instance.deployment().trim();
        if (!deployment.isEmpty() && !allowed.contains(deployment)) {
            throw new ConfigException("deployment: допустимые значения: " + String.join(", ", allowed));
        }
    }

    public static AuthProvider authProvider(ConnectorInstance instance, CredentialMaterial credentials) {
        if (credentials == null || !credentials.hasSecret()) {
            throw new ConfigException("Секрет не задан. Сохраните PAT или пароль коннектора.");
        }
        SecretString secret = credentials.secret();
        return switch (instance.authMethod()) {
            case PAT -> AuthProvider.bearer(secret);
            case USERNAME_PASSWORD -> {
                requireUsername(instance);
                String username = credentials.username() == null || credentials.username().isBlank()
                        ? instance.username()
                        : credentials.username();
                yield AuthProvider.basic(username, secret);
            }
        };
    }
}
