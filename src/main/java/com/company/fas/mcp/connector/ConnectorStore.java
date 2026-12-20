package com.company.fas.mcp.connector;

/**
 * Persistent connector configuration. Secrets are stored separately in {@link CredentialStore}.
 */
public interface ConnectorStore {

    java.util.List<ConnectorInstance> load();

    void save(java.util.List<ConnectorInstance> instances);
}
