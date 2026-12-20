package com.company.fas.mcp.confluence.model;

import java.util.List;

/**
 * Full page returned by {@code get_page}.
 *
 * @param contentMarkdown page body converted from XHTML Storage Format to Markdown
 * @param contentFormat   always {@code markdown}; the original XHTML is returned in {@code xhtml}
 * @param xhtml           original Confluence Storage Format body (may be truncated)
 * @param truncated       whether the body was truncated because of the configured size limit
 */
public record ConfluencePage(
        String pageId,
        String title,
        String spaceKey,
        String spaceName,
        String url,
        Integer version,
        String author,
        String lastModified,
        String status,
        String contentFormat,
        String contentMarkdown,
        String xhtml,
        boolean truncated,
        List<ConfluencePageRef> ancestors,
        List<ConfluencePageRef> children) {
}
