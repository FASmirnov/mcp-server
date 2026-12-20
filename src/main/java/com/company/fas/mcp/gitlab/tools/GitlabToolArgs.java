package com.company.fas.mcp.gitlab.tools;

import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.mcp.ToolArguments;
import com.company.fas.mcp.mcp.ToolSchema;

import java.util.Map;

/**
 * Shared argument helpers for GitLab tools: page-based pagination and result envelope.
 */
final class GitlabToolArgs {

    private GitlabToolArgs() {
    }

    static ToolSchema.Builder pageSchema(Limits limits) {
        return ToolSchema.object()
                .property("page", ToolSchema.integer("Page number, default 1"))
                .property("max_results", ToolSchema.integer("Items per page (1.." + limits.maxPageSize()
                        + "), default " + limits.defaultPageSize()));
    }

    static ToolSchema.Builder projectSchema(Limits limits) {
        return pageSchema(limits)
                .property("project", ToolSchema.string("Project id (number) or path 'group/sub/project'"))
                .required("project");
    }

    static int page(ToolArguments args) {
        return args.optionalInt("page", 1, 1, Integer.MAX_VALUE);
    }

    static int perPage(ToolArguments args, Limits limits) {
        return args.optionalInt("max_results", limits.defaultPageSize(), 1, limits.maxPageSize());
    }

    static long iid(ToolArguments args) {
        long value = args.optionalInt("iid", -1, 1, Integer.MAX_VALUE);
        if (value < 0) {
            throw new com.company.fas.mcp.common.exception.FasMcpException(
                    com.company.fas.mcp.common.exception.ErrorCode.INVALID_ARGUMENTS,
                    "Параметр 'iid' обязателен.");
        }
        return value;
    }

    static Map<String, Object> pageResult(String key,
                                          com.company.fas.mcp.common.model.PageResult<Map<String, Object>> page,
                                          int pageNumber) {
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("page", pageNumber);
        result.put("per_page", page.maxResults());
        result.put("total", page.total());
        result.put("has_more", page.hasMore());
        result.put("next_page", page.hasMore() ? pageNumber + 1 : null);
        result.put("returned", page.items().size());
        result.put(key, page.items());
        return result;
    }
}
