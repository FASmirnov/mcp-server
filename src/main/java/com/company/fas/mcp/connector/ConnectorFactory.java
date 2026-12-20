package com.company.fas.mcp.connector;

import com.company.fas.mcp.common.http.HttpSettings;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.mcp.McpTool;

import java.util.List;

/**
 * Creates runtimes for one connector type.
 */
public interface ConnectorFactory {

    ConnectorDescriptor descriptor();

    /**
     * Validates non-secret settings. Must not perform network calls.
     */
    void validate(ConnectorInstance instance);

    ConnectorRuntime create(ConnectorInstance instance, CredentialMaterial credentials,
                            HttpSettings http, Limits limits, String userAgent);

    /**
     * Tools the connector would expose for the given instance. Used by the UI before a runtime is created.
     */
    default List<McpTool> tools(ConnectorInstance instance, CredentialMaterial credentials,
                                HttpSettings http, Limits limits, String userAgent) {
        return create(instance, credentials, http, limits, userAgent).tools();
    }
}
