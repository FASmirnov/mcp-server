package com.company.fas.mcp.common.http;

import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.exception.ErrorCode;

import java.util.Locale;
import java.util.Set;

/**
 * Defence-in-depth guard for the READ ONLY MVP constraint: only HTTP GET requests are allowed.
 */
public final class ReadOnlyGuard {

    private static final Set<String> ALLOWED_METHODS = Set.of("GET");

    private ReadOnlyGuard() {
    }

    public static void verifyMethod(String method) {
        if (method == null || !ALLOWED_METHODS.contains(method.toUpperCase(Locale.ROOT))) {
            throw new FasMcpException(ErrorCode.READ_ONLY_VIOLATION,
                    "Сервер работает в режиме только чтения (READ ONLY). HTTP-метод " + method + " запрещён.");
        }
    }

    public static boolean isAllowed(String method) {
        return method != null && ALLOWED_METHODS.contains(method.toUpperCase(Locale.ROOT));
    }
}
