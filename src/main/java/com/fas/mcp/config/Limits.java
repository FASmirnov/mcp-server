package com.company.fas.mcp.config;

import java.time.Duration;

/**
 * Response size, pagination and recursion limits.
 */
public record Limits(
        int defaultPageSize,
        int maxPageSize,
        int maxResponseBytes,
        int maxPageContentChars,
        int maxTreeDepth,
        int maxTreeNodes,
        int maxRetries,
        Duration maxRetryWait) {

    public Limits withMaxResponseBytes(int value) {
        return new Limits(defaultPageSize, maxPageSize, value, maxPageContentChars, maxTreeDepth, maxTreeNodes,
                maxRetries, maxRetryWait);
    }
}
