package com.company.fas.mcp.desktop;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;

/**
 * Decides whether the process should start the desktop UI or the STDIO MCP server.
 */
public final class DesktopMode {

    private DesktopMode() {
    }

    public static boolean isRequested(String[] args) {
        if (hasExplicitStdio(args)) {
            return false;
        }
        if (hasAny(args, "--desktop", "--ui", "-ui")) {
            return true;
        }
        return truthy(System.getProperty("fas.mcp.ui"))
                || truthy(System.getProperty("atlassian.mcp.ui"))
                || truthy(System.getenv("FAS_MCP_UI"))
                || truthy(System.getenv("ATLASSIAN_MCP_UI"));
    }

    private static boolean hasExplicitStdio(String[] args) {
        if (args == null) {
            return false;
        }
        for (String arg : args) {
            if (arg == null) {
                continue;
            }
            if ("--stdio".equals(arg) || "--mcp".equals(arg) || "--config".equals(arg) || "-c".equals(arg)
                    || arg.startsWith("--config=")) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasAny(String[] args, String... values) {
        if (args == null) {
            return false;
        }
        return Arrays.stream(args).anyMatch(arg -> arg != null && Arrays.asList(values).contains(arg));
    }

    private static boolean truthy(String value) {
        return value != null && Set.of("1", "true", "yes", "on").contains(value.trim().toLowerCase(Locale.ROOT));
    }
}
