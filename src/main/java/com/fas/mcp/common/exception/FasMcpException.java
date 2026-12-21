package com.company.fas.mcp.common.exception;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Central exception for all expected failures (configuration, Atlassian REST API, validation).
 * The message is written for an AI agent: short, actionable, and free of secrets or internal details.
 */
public class FasMcpException extends RuntimeException {

    private final ErrorCode errorCode;
    private final Map<String, Object> details;

    public FasMcpException(ErrorCode errorCode, String message) {
        this(errorCode, message, null, Collections.emptyMap());
    }

    public FasMcpException(ErrorCode errorCode, String message, Throwable cause) {
        this(errorCode, message, cause, Collections.emptyMap());
    }

    public FasMcpException(ErrorCode errorCode, String message, Map<String, Object> details) {
        this(errorCode, message, null, details);
    }

    public FasMcpException(ErrorCode errorCode, String message, Throwable cause, Map<String, Object> details) {
        super(message, cause);
        this.errorCode = errorCode;
        this.details = details == null || details.isEmpty()
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(details));
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    public Map<String, Object> details() {
        return details;
    }

    /**
     * Message in the format expected by MCP clients: {@code CODE: human readable explanation}.
     */
    public String toAgentMessage() {
        return errorCode.code() + ": " + getMessage();
    }

    @Override
    public String toString() {
        return "FasMcpException[" + errorCode.code() + ": " + getMessage() + "]";
    }
}
