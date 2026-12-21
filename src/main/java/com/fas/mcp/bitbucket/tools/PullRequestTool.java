package com.company.fas.mcp.bitbucket.tools;

import com.company.fas.mcp.bitbucket.BitbucketApi;
import com.company.fas.mcp.mcp.McpTool;
import com.company.fas.mcp.mcp.ToolArguments;
import com.company.fas.mcp.mcp.ToolSchema;

import java.util.Map;

/**
 * MCP tool {@code pull_request}: full details of one Bitbucket pull request.
 */
public final class PullRequestTool implements McpTool {

    private final BitbucketApi client;

    public PullRequestTool(BitbucketApi client) {
        this.client = client;
    }

    @Override
    public String name() {
        return "pull_request";
    }

    @Override
    public String description() {
        return "Get full details of one Bitbucket pull request by id: title, state, author, reviewers, source and target branches, links. The id comes from the pull_requests tool.";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchema.object()
                .property("project_key", ToolSchema.string("Bitbucket project key"))
                .property("repo_slug", ToolSchema.string("Repository slug"))
                .property("id", ToolSchema.integer("Pull request id"))
                .required("project_key", "repo_slug", "id")
                .build();
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        ToolArguments args = ToolArguments.of(arguments);
        String projectKey = args.requireString("project_key");
        String repoSlug = args.requireString("repo_slug");
        int id = args.optionalInt("id", -1, 1, Integer.MAX_VALUE);
        if (id < 0) {
            throw new com.company.fas.mcp.common.exception.FasMcpException(
                    com.company.fas.mcp.common.exception.ErrorCode.INVALID_ARGUMENTS,
                    "Параметр 'id' обязателен.");
        }
        return client.pullRequest(projectKey, repoSlug, id);
    }
}
