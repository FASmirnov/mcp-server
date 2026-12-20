package com.company.fas.mcp.application;

import com.company.fas.mcp.common.auth.AuthProvider;
import com.company.fas.mcp.common.exception.AtlassianService;
import com.company.fas.mcp.common.http.HttpClientFactory;
import com.company.fas.mcp.common.http.HttpSettings;
import com.company.fas.mcp.common.http.ReadOnlyHttpClient;
import com.company.fas.mcp.common.util.SecretMasker;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.config.ResolvedConfig;
import com.company.fas.mcp.confluence.ConfluenceClient;
import com.company.fas.mcp.confluence.ConfluenceConfig;
import com.company.fas.mcp.confluence.ConfluenceEndpoints;
import com.company.fas.mcp.confluence.tools.ConfluenceTools;
import com.company.fas.mcp.jira.JiraApiVersionResolver;
import com.company.fas.mcp.jira.JiraClient;
import com.company.fas.mcp.jira.JiraConfig;
import com.company.fas.mcp.jira.tools.JiraTools;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.http.HttpClient;

/**
 * Wires configuration, HTTP clients and MCP tools together.
 * Jira and Confluence are optional and independent: disabled modules register no tools.
 */
public final class ApplicationConfig {

    private static final Logger log = LoggerFactory.getLogger(ApplicationConfig.class);

    private final ResolvedConfig config;
    private final ToolRegistry toolRegistry = new ToolRegistry();
    private final String userAgent;

    public ApplicationConfig(ResolvedConfig config) {
        this.config = config;
        this.userAgent = config.server().nameOrDefault() + "/" + config.server().versionOrDefault();
    }

    public ToolRegistry toolRegistry() {
        return toolRegistry;
    }

    public ResolvedConfig config() {
        return config;
    }

    public String serverName() {
        return config.server().nameOrDefault();
    }

    public String serverVersion() {
        return config.server().versionOrDefault();
    }

    /**
     * Registers the MCP tools of every enabled module.
     */
    public void initialize() {
        config.jira().ifPresent(this::initializeJira);
        config.confluence().ifPresent(this::initializeConfluence);
        toolRegistry.validateToolNames();
        log.info("MCP tools registered: {}", toolRegistry.toolNames());
    }

    private void initializeJira(JiraConfig jiraConfig) {
        HttpSettings settings = config.http().withRequestTimeout(jiraConfig.timeout());
        HttpClient httpClient = HttpClientFactory.create(settings);
        ReadOnlyHttpClient readOnlyHttpClient = new ReadOnlyHttpClient(
                httpClient,
                jiraConfig.baseUrl(),
                AuthProvider.bearer(jiraConfig.pat()),
                AtlassianService.JIRA,
                settings,
                userAgent);
        JiraApiVersionResolver versionResolver = new JiraApiVersionResolver(readOnlyHttpClient, jiraConfig.apiVersion());
        JiraClient jiraClient = new JiraClient(readOnlyHttpClient, versionResolver);

        Limits limits = config.limits();
        for (McpTool tool : JiraTools.create(jiraClient, limits)) {
            toolRegistry.register(tool);
        }
        log.info("Jira module enabled: {} (api version: {})", jiraConfig.baseUrl(), jiraConfig.apiVersion());
    }

    private void initializeConfluence(ConfluenceConfig confluenceConfig) {
        HttpSettings settings = config.http().withRequestTimeout(confluenceConfig.timeout());
        HttpClient httpClient = HttpClientFactory.create(settings);
        ReadOnlyHttpClient readOnlyHttpClient = new ReadOnlyHttpClient(
                httpClient,
                confluenceConfig.baseUrl(),
                AuthProvider.bearer(confluenceConfig.pat()),
                AtlassianService.CONFLUENCE,
                settings,
                userAgent);
        ConfluenceEndpoints endpoints = new ConfluenceEndpoints(confluenceConfig.apiVersion());
        ConfluenceClient confluenceClient = new ConfluenceClient(readOnlyHttpClient, endpoints, config.limits());

        Limits limits = config.limits();
        for (McpTool tool : ConfluenceTools.create(confluenceClient, limits)) {
            toolRegistry.register(tool);
        }
        log.info("Confluence module enabled: {} (api version: {})", confluenceConfig.baseUrl(), confluenceConfig.apiVersion());
    }

    /**
     * Registers PAT values with the log masker so they can never leak into logs.
     */
    public void registerSecretsForMasking() {
        config.jira().ifPresent(jira -> SecretMasker.register(jira.pat().reveal()));
        config.confluence().ifPresent(confluence -> SecretMasker.register(confluence.pat().reveal()));
    }
}
