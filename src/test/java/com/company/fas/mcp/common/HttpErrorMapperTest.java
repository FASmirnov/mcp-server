package com.company.fas.mcp.common;

import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.exception.AtlassianService;
import com.company.fas.mcp.common.exception.ErrorCode;
import com.company.fas.mcp.common.exception.HttpErrorMapper;
import com.company.fas.mcp.common.exception.RetryAfterParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HttpErrorMapperTest {

    @Test
    void mapsJiraStatuses() {
        assertEquals(ErrorCode.JIRA_AUTHENTICATION_FAILED, HttpErrorMapper.codeForStatus(AtlassianService.JIRA, 401));
        assertEquals(ErrorCode.JIRA_ACCESS_DENIED, HttpErrorMapper.codeForStatus(AtlassianService.JIRA, 403));
        assertEquals(ErrorCode.JIRA_RESOURCE_NOT_FOUND, HttpErrorMapper.codeForStatus(AtlassianService.JIRA, 404));
        assertEquals(ErrorCode.JIRA_RATE_LIMITED, HttpErrorMapper.codeForStatus(AtlassianService.JIRA, 429));
        assertEquals(ErrorCode.JIRA_SERVER_ERROR, HttpErrorMapper.codeForStatus(AtlassianService.JIRA, 500));
        assertEquals(ErrorCode.JIRA_SERVICE_UNAVAILABLE, HttpErrorMapper.codeForStatus(AtlassianService.JIRA, 502));
        assertEquals(ErrorCode.JIRA_SERVICE_UNAVAILABLE, HttpErrorMapper.codeForStatus(AtlassianService.JIRA, 503));
    }

    @Test
    void mapsConfluenceStatuses() {
        assertEquals(ErrorCode.CONFLUENCE_AUTHENTICATION_FAILED,
                HttpErrorMapper.codeForStatus(AtlassianService.CONFLUENCE, 401));
        assertEquals(ErrorCode.CONFLUENCE_ACCESS_DENIED,
                HttpErrorMapper.codeForStatus(AtlassianService.CONFLUENCE, 403));
        assertEquals(ErrorCode.CONFLUENCE_RESOURCE_NOT_FOUND,
                HttpErrorMapper.codeForStatus(AtlassianService.CONFLUENCE, 404));
    }

    @Test
    void buildsAgentFriendlyMessageWithCode() {
        FasMcpException exception = HttpErrorMapper.mapHttpError(AtlassianService.JIRA, 401, "{}", null);
        assertEquals("JIRA_AUTHENTICATION_FAILED: Не удалось выполнить авторизацию в Jira. Проверьте PAT и его срок действия.",
                exception.toAgentMessage());
    }

    @Test
    void extractsJiraErrorMessages() {
        String body = "{\"errorMessages\":[\"Issue does not exist\"],\"errors\":{\"summary\":\"required\"}}";
        FasMcpException exception = HttpErrorMapper.mapHttpError(AtlassianService.JIRA, 400, body, null);
        assertTrue(exception.getMessage().contains("Issue does not exist"), exception.getMessage());
        assertTrue(exception.getMessage().contains("summary: required"), exception.getMessage());
    }

    @Test
    void extractsConfluenceMessage() {
        String body = "{\"statusCode\":404,\"message\":\"No content found with id 999\"}";
        FasMcpException exception = HttpErrorMapper.mapHttpError(AtlassianService.CONFLUENCE, 404, body, null);
        assertTrue(exception.getMessage().contains("No content found with id 999"), exception.getMessage());
    }

    @Test
    void doesNotEchoHtmlBodies() {
        FasMcpException exception = HttpErrorMapper.mapHttpError(AtlassianService.CONFLUENCE, 400,
                "<html><body>Error</body></html>", null);
        assertFalse(exception.getMessage().contains("<html>"), exception.getMessage());
    }

    @Test
    void includesRetryAfterForRateLimiting() {
        FasMcpException exception = HttpErrorMapper.mapHttpError(AtlassianService.JIRA, 429, "", "42");
        assertEquals(42L, exception.details().get("retry_after_seconds"));
        assertTrue(exception.getMessage().contains("42"), exception.getMessage());
    }

    @Test
    void parsesRetryAfterHeader() {
        assertEquals(30L, RetryAfterParser.parseSeconds("30"));
        assertEquals(0L, RetryAfterParser.parseSeconds("-5"));
        assertNull(RetryAfterParser.parseSeconds(null));
        assertNull(RetryAfterParser.parseSeconds("not-a-date"));
    }

    @Test
    void truncatesLongErrorBodies() {
        String longBody = "{\"message\":\"" + "x".repeat(1000) + "\"}";
        FasMcpException exception = HttpErrorMapper.mapHttpError(AtlassianService.CONFLUENCE, 400, longBody, null);
        assertTrue(exception.getMessage().length() < 400, "Message must be truncated: " + exception.getMessage().length());
    }
}
