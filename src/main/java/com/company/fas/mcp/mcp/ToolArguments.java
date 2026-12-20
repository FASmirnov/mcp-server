package com.company.fas.mcp.mcp;

import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.exception.ErrorCode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Type-safe extraction of MCP tool arguments with validation.
 * Values outside the allowed range are clamped so that a tool call never fails only because
 * the model asked for a larger page than the server allows.
 */
public final class ToolArguments {

    private final Map<String, Object> raw;

    private ToolArguments(Map<String, Object> raw) {
        this.raw = raw == null ? Map.of() : raw;
    }

    public static ToolArguments of(Map<String, Object> raw) {
        return new ToolArguments(raw);
    }

    public String requireString(String name) {
        Object value = raw.get(name);
        if (value == null) {
            throw invalid("Параметр '" + name + "' обязателен.");
        }
        if (!(value instanceof String text) || text.isBlank()) {
            throw invalid("Параметр '" + name + "' должен быть непустой строкой.");
        }
        return text.trim();
    }

    public String optionalString(String name) {
        Object value = raw.get(name);
        if (value == null) {
            return null;
        }
        if (!(value instanceof String text)) {
            throw invalid("Параметр '" + name + "' должен быть строкой.");
        }
        String trimmed = text.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public int optionalInt(String name, int defaultValue, int min, int max) {
        Object value = raw.get(name);
        if (value == null) {
            return defaultValue;
        }
        int parsed;
        if (value instanceof Number number) {
            parsed = number.intValue();
        } else if (value instanceof String text && !text.isBlank()) {
            try {
                parsed = Integer.parseInt(text.trim());
            } catch (NumberFormatException e) {
                throw invalid("Параметр '" + name + "' должен быть целым числом, получено '" + text + "'.");
            }
        } else {
            throw invalid("Параметр '" + name + "' должен быть целым числом.");
        }
        if (parsed < min) {
            return min;
        }
        return Math.min(parsed, max);
    }

    public boolean optionalBoolean(String name, boolean defaultValue) {
        Object value = raw.get(name);
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof String text) {
            if ("true".equalsIgnoreCase(text.trim())) {
                return true;
            }
            if ("false".equalsIgnoreCase(text.trim())) {
                return false;
            }
        }
        throw invalid("Параметр '" + name + "' должен быть логическим значением (true/false).");
    }

    public List<String> optionalStringList(String name) {
        Object value = raw.get(name);
        if (value == null) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                if (item == null) {
                    continue;
                }
                if (item instanceof String text) {
                    if (!text.isBlank()) {
                        result.add(text.trim());
                    }
                } else {
                    throw invalid("Параметр '" + name + "' должен быть массивом строк.");
                }
            }
        } else if (value instanceof String text && !text.isBlank()) {
            for (String part : text.split(",")) {
                if (!part.isBlank()) {
                    result.add(part.trim());
                }
            }
        } else {
            throw invalid("Параметр '" + name + "' должен быть массивом строк или строкой через запятую.");
        }
        return List.copyOf(result);
    }

    private static FasMcpException invalid(String message) {
        return new FasMcpException(ErrorCode.INVALID_ARGUMENTS, message);
    }
}
