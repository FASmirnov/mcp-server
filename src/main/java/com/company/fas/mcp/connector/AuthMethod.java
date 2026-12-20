package com.company.fas.mcp.connector;

/**
 * Authentication method offered by a connector.
 */
public enum AuthMethod {

    PAT("Personal Access Token"),
    USERNAME_PASSWORD("Логин и пароль");

    private final String displayName;

    AuthMethod(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
