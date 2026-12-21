package com.company.fas.mcp.common.model;

import java.util.List;

/**
 * Generic paginated result.
 *
 * @param items      items of the current page
 * @param startAt    offset of the first returned item (0-based)
 * @param maxResults requested page size
 * @param total      total number of items if the server reported it, otherwise {@code null}
 * @param hasMore    whether more items exist after this page
 * @param <T>        item type
 */
public record PageResult<T>(List<T> items, int startAt, int maxResults, Integer total, boolean hasMore) {

    public static <T> PageResult<T> of(List<T> items, int startAt, int maxResults, Integer total, boolean hasMore) {
        return new PageResult<>(List.copyOf(items), startAt, maxResults, total, hasMore);
    }
}
