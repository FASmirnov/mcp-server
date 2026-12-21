package com.company.fas.mcp.config;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/**
 * Raw YAML configuration model (see {@code application-example.yml}).
 *
 * <p>All sections are optional in the file; defaults are applied by accessor helpers
 * and by {@link ConfigValidator}.
 */
@JsonNaming(PropertyNamingStrategies.KebabCaseStrategy.class)
public record ServerProperties(
        ServerSection server,
        JiraSection jira,
        ConfluenceSection confluence,
        HttpSection http,
        LimitsSection limits,
        LoggingSection logging,
        ConfigSection config) {

    public static final String DEFAULT_SERVER_NAME = "fas-mcp";
    public static final String DEFAULT_SERVER_VERSION = "0.1.0";

    public ServerSection serverOrDefault() {
        return server != null ? server : new ServerSection(DEFAULT_SERVER_NAME, DEFAULT_SERVER_VERSION);
    }

    /**
     * An absent module section means the module is disabled.
     */
    public JiraSection jiraOrDefault() {
        return jira != null ? jira : new JiraSection(false, null, null, null, null);
    }

    /**
     * An absent module section means the module is disabled.
     */
    public ConfluenceSection confluenceOrDefault() {
        return confluence != null ? confluence : new ConfluenceSection(false, null, null, null, null);
    }

    public HttpSection httpOrDefault() {
        return http != null ? http : new HttpSection(null, null, null);
    }

    public LimitsSection limitsOrDefault() {
        return limits != null ? limits : new LimitsSection(null, null, null, null, null, null, null, null);
    }

    public LoggingSection loggingOrDefault() {
        return logging != null ? logging : new LoggingSection(null, null, null);
    }

    @JsonNaming(PropertyNamingStrategies.KebabCaseStrategy.class)
    public record ServerSection(String name, String version) {
        public String nameOrDefault() {
            return isBlank(name) ? DEFAULT_SERVER_NAME : name.trim();
        }

        public String versionOrDefault() {
            return isBlank(version) ? DEFAULT_SERVER_VERSION : version.trim();
        }
    }

    @JsonNaming(PropertyNamingStrategies.KebabCaseStrategy.class)
    public record JiraSection(Boolean enabled, String baseUrl, String apiVersion, String pat, String timeout) {
        public boolean enabledOrDefault() {
            return enabled == null || enabled;
        }

        public String baseUrlRaw() {
            return baseUrl == null ? "" : baseUrl.trim();
        }

        public String apiVersionOrDefault() {
            return isBlank(apiVersion) ? "auto" : apiVersion.trim();
        }

        public String patRaw() {
            return pat == null ? "" : pat.trim();
        }

        public String timeoutOrDefault() {
            return isBlank(timeout) ? "30s" : timeout.trim();
        }
    }

    @JsonNaming(PropertyNamingStrategies.KebabCaseStrategy.class)
    public record ConfluenceSection(Boolean enabled, String baseUrl, String apiVersion, String pat, String timeout) {
        public boolean enabledOrDefault() {
            return enabled == null || enabled;
        }

        public String baseUrlRaw() {
            return baseUrl == null ? "" : baseUrl.trim();
        }

        public String apiVersionOrDefault() {
            return isBlank(apiVersion) ? "v1" : apiVersion.trim();
        }

        public String patRaw() {
            return pat == null ? "" : pat.trim();
        }

        public String timeoutOrDefault() {
            return isBlank(timeout) ? "30s" : timeout.trim();
        }
    }

    @JsonNaming(PropertyNamingStrategies.KebabCaseStrategy.class)
    public record HttpSection(String connectTimeout, ProxySection proxy, SslSection ssl) {
        public String connectTimeoutOrDefault() {
            return isBlank(connectTimeout) ? "10s" : connectTimeout.trim();
        }

        public ProxySection proxyOrDefault() {
            return proxy != null ? proxy : new ProxySection(null, null, null, null, null);
        }

        public SslSection sslOrDefault() {
            return ssl != null ? ssl : new SslSection(null, null, null);
        }
    }

    @JsonNaming(PropertyNamingStrategies.KebabCaseStrategy.class)
    public record ProxySection(Boolean enabled, String host, Integer port, String username, String password) {
        public boolean enabledOrDefault() {
            return enabled != null && enabled;
        }

        public String hostRaw() {
            return host == null ? "" : host.trim();
        }

        public int portOrDefault() {
            return port == null ? 8080 : port;
        }

        public String usernameRaw() {
            return username == null ? "" : username.trim();
        }

        public String passwordRaw() {
            return password == null ? "" : password;
        }
    }

    @JsonNaming(PropertyNamingStrategies.KebabCaseStrategy.class)
    public record SslSection(String trustStore, String trustStorePassword, String caCertificate) {
        public String trustStoreRaw() {
            return trustStore == null ? "" : trustStore.trim();
        }

        public String trustStorePasswordRaw() {
            return trustStorePassword == null ? "" : trustStorePassword;
        }

        public String caCertificateRaw() {
            return caCertificate == null ? "" : caCertificate.trim();
        }
    }

    @JsonNaming(PropertyNamingStrategies.KebabCaseStrategy.class)
    public record LimitsSection(
            Integer defaultPageSize,
            Integer maxPageSize,
            Integer maxResponseBytes,
            Integer maxPageContentChars,
            Integer maxTreeDepth,
            Integer maxTreeNodes,
            Integer maxRetries,
            String maxRetryWait) {

        public int defaultPageSizeOrDefault() {
            return defaultPageSize == null ? 50 : defaultPageSize;
        }

        public int maxPageSizeOrDefault() {
            return maxPageSize == null ? 200 : maxPageSize;
        }

        public int maxResponseBytesOrDefault() {
            return maxResponseBytes == null ? 10 * 1024 * 1024 : maxResponseBytes;
        }

        public int maxPageContentCharsOrDefault() {
            return maxPageContentChars == null ? 200_000 : maxPageContentChars;
        }

        public int maxTreeDepthOrDefault() {
            return maxTreeDepth == null ? 3 : maxTreeDepth;
        }

        public int maxTreeNodesOrDefault() {
            return maxTreeNodes == null ? 200 : maxTreeNodes;
        }

        public int maxRetriesOrDefault() {
            return maxRetries == null ? 2 : maxRetries;
        }

        public String maxRetryWaitOrDefault() {
            return isBlank(maxRetryWait) ? "10s" : maxRetryWait.trim();
        }
    }

    @JsonNaming(PropertyNamingStrategies.KebabCaseStrategy.class)
    public record LoggingSection(String level, Boolean maskSecrets, String file) {
        public String levelOrDefault() {
            return isBlank(level) ? "INFO" : level.trim();
        }

        public boolean maskSecretsOrDefault() {
            return maskSecrets == null || maskSecrets;
        }

        public String fileRaw() {
            return file == null ? "" : file.trim();
        }
    }

    @JsonNaming(PropertyNamingStrategies.KebabCaseStrategy.class)
    public record ConfigSection(String file) {
        public String fileRaw() {
            return file == null ? "" : file.trim();
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
