package com.company.fas.mcp.common.exception;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * Parses the HTTP {@code Retry-After} header (delta-seconds or HTTP-date).
 */
public final class RetryAfterParser {

    private RetryAfterParser() {
    }

    /**
     * @return delay in seconds (never negative) or {@code null} if the header is absent or unparseable
     */
    public static Long parseSeconds(String headerValue) {
        if (headerValue == null || headerValue.isBlank()) {
            return null;
        }
        String value = headerValue.trim();
        try {
            long seconds = Long.parseLong(value);
            return Math.max(0, seconds);
        } catch (NumberFormatException ignored) {
            // Fall through to HTTP-date parsing.
        }
        try {
            ZonedDateTime date = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME);
            long seconds = Duration.between(ZonedDateTime.now(date.getZone()), date).getSeconds();
            return Math.max(0, seconds);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }
}
