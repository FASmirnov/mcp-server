package com.company.fas.mcp.config;

/**
 * Raised when the configuration file is missing, malformed or incomplete.
 */
public class ConfigException extends RuntimeException {

    public ConfigException(String message) {
        super(message);
    }

    public ConfigException(String message, Throwable cause) {
        super(message, cause);
    }
}
