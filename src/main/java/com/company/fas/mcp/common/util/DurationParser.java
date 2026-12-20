package com.company.fas.mcp.common.util;

import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses human friendly durations such as {@code 30s}, {@code 500ms}, {@code 2m}, {@code 1h}.
 * A plain number is interpreted as seconds. ISO-8601 ({@code PT30S}) is accepted as well.
 */
public final class DurationParser {

    private static final Pattern SIMPLE = Pattern.compile("^\\s*(\\d+)\\s*(ms|s|m|h|d)?\\s*$");

    private DurationParser() {
    }

    public static Duration parse(String value, Duration defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        String trimmed = value.trim();
        Matcher matcher = SIMPLE.matcher(trimmed);
        if (matcher.matches()) {
            long amount = Long.parseLong(matcher.group(1));
            String unit = matcher.group(2) == null ? "s" : matcher.group(2);
            return switch (unit) {
                case "ms" -> Duration.ofMillis(amount);
                case "s" -> Duration.ofSeconds(amount);
                case "m" -> Duration.ofMinutes(amount);
                case "h" -> Duration.ofHours(amount);
                case "d" -> Duration.ofDays(amount);
                default -> Duration.ofSeconds(amount);
            };
        }
        try {
            return Duration.parse(trimmed);
        } catch (Exception e) {
            throw new IllegalArgumentException(
                    "Некорректное значение длительности: '" + value + "'. Ожидается формат 30s, 500ms, 2m, 1h.");
        }
    }
}
