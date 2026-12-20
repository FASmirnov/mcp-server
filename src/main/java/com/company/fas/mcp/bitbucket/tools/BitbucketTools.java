package com.company.fas.mcp.bitbucket.tools;

import com.company.fas.mcp.bitbucket.BitbucketApi;
import com.company.fas.mcp.config.Limits;
import com.company.fas.mcp.mcp.McpTool;

import java.util.List;

/**
 * Factory for the read-only Bitbucket Data Center MCP tools.
 */
public final class BitbucketTools {

    private BitbucketTools() {
    }

    public static List<McpTool> create(BitbucketApi client, Limits limits) {
        return List.of(
                new ProjectsTool(client, limits),
                new RepositoriesTool(client, limits),
                new PullRequestsTool(client, limits),
                new PullRequestTool(client),
                new PullRequestCommentsTool(client, limits),
                new CommitsTool(client, limits));
    }
}
