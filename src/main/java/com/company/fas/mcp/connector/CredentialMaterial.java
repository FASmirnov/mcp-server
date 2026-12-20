package com.company.fas.mcp.connector;

import com.company.fas.mcp.common.auth.SecretString;

/**
 * Secret material supplied for one connection test or save operation.
 * The username is not secret and is stored in the connector configuration.
 */
public record CredentialMaterial(String username, SecretString secret) {

    public static CredentialMaterial pat(SecretString token) {
        return new CredentialMaterial(null, token);
    }

    public static CredentialMaterial basic(String username, SecretString password) {
        return new CredentialMaterial(username, password);
    }

    public boolean hasSecret() {
        return secret != null && !secret.isBlank();
    }

    @Override
    public String toString() {
        return "CredentialMaterial[username=" + username + ", secret=****]";
    }
}
