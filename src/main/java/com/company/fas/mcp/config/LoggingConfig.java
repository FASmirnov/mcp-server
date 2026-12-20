package com.company.fas.mcp.config;

/**
 * Logging settings applied at startup.
 *
 * @param level       root log level (TRACE, DEBUG, INFO, WARN, ERROR)
 * @param maskSecrets mask registered PAT values in log output (always recommended)
 * @param file        optional log file path; logs always go to STDERR as well
 */
public record LoggingConfig(String level, boolean maskSecrets, String file) {
}
