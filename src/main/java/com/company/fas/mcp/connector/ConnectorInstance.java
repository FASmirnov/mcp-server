package com.company.fas.mcp.connector;

import java.net.URI;
import java.time.Duration;

/**
 * Persisted, non-secret connector configuration.
 *
 * @param secretRef reference to the secret stored in {@link CredentialStore}; never the secret itself
 * @param sslVerify when {@code false}, TLS certificate verification is disabled for this connector
 *                  (needed for self-signed certificates; use with care)
 * @param readOnly  reserved for future write-capable connectors; all current tools are read-only anyway
 */
public record ConnectorInstance(
        String id,
        String type,
        String displayName,
        boolean enabled,
        URI baseUrl,
        String deployment,
        String apiVersion,
        Duration timeout,
        AuthMethod authMethod,
        String username,
        String secretRef,
        boolean sslVerify,
        boolean readOnly) {

    public ConnectorInstance withEnabled(boolean enabled) {
        return new ConnectorInstance(id, type, displayName, enabled, baseUrl, deployment, apiVersion, timeout,
                authMethod, username, secretRef, sslVerify, readOnly);
    }

    @Override
    public String toString() {
        return "ConnectorInstance[id=" + id + ", type=" + type + ", displayName=" + displayName
                + ", enabled=" + enabled + ", baseUrl=" + baseUrl + ", deployment=" + deployment
                + ", apiVersion=" + apiVersion
                + ", timeout=" + timeout + ", authMethod=" + authMethod + ", username=" + username
                + ", secretRef=" + secretRef + ", sslVerify=" + sslVerify + ", readOnly=" + readOnly + "]";
    }
}
