package com.company.fas.mcp.mcp;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolArgumentsTest {

    @Test
    void requiresString() {
        ToolArguments args = ToolArguments.of(Map.of());
        var exception = assertThrows(com.company.fas.mcp.common.exception.FasMcpException.class,
                () -> args.requireString("jql"));
        assertEquals(com.company.fas.mcp.common.exception.ErrorCode.INVALID_ARGUMENTS, exception.errorCode());
        assertTrue(exception.getMessage().contains("jql"));
    }

    @Test
    void rejectsBlankRequiredString() {
        ToolArguments args = ToolArguments.of(Map.of("jql", "   "));
        assertThrows(com.company.fas.mcp.common.exception.FasMcpException.class,
                () -> args.requireString("jql"));
    }

    @Test
    void clampsIntegers() {
        ToolArguments args = ToolArguments.of(Map.of("max", 5000, "min", -3));
        assertEquals(200, args.optionalInt("max", 50, 1, 200));
        assertEquals(1, args.optionalInt("min", 50, 1, 200));
        assertEquals(50, args.optionalInt("absent", 50, 1, 200));
    }

    @Test
    void parsesNumericStrings() {
        ToolArguments args = ToolArguments.of(Map.of("start", "15"));
        assertEquals(15, args.optionalInt("start", 0, 0, 100));
    }

    @Test
    void rejectsInvalidNumbers() {
        ToolArguments args = ToolArguments.of(Map.of("start", "abc"));
        assertThrows(com.company.fas.mcp.common.exception.FasMcpException.class,
                () -> args.optionalInt("start", 0, 0, 100));
    }

    @Test
    void parsesBooleans() {
        assertEquals(true, ToolArguments.of(Map.of("flag", true)).optionalBoolean("flag", false));
        assertEquals(false, ToolArguments.of(Map.of("flag", "false")).optionalBoolean("flag", true));
        assertEquals(true, ToolArguments.of(Map.of()).optionalBoolean("flag", true));
    }

    @Test
    void parsesStringLists() {
        assertEquals(List.of("a", "b"), ToolArguments.of(Map.of("f", List.of("a", "b"))).optionalStringList("f"));
        assertEquals(List.of("a", "b"), ToolArguments.of(Map.of("f", "a, b")).optionalStringList("f"));
        assertEquals(List.of(), ToolArguments.of(Map.of()).optionalStringList("f"));
    }

    @Test
    void rejectsInvalidListValues() {
        assertThrows(com.company.fas.mcp.common.exception.FasMcpException.class,
                () -> ToolArguments.of(Map.of("f", List.of(1, 2))).optionalStringList("f"));
    }

    @Test
    void returnsNullForAbsentOptionalString() {
        assertEquals(null, ToolArguments.of(Map.of()).optionalString("space_key"));
        assertEquals(null, ToolArguments.of(Map.of("space_key", "  ")).optionalString("space_key"));
    }
}
