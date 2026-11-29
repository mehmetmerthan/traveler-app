package com.gezgin.admin;

import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.common.graphql.TimeIdCursor;
import java.time.Instant;
import java.util.List;
import java.util.function.Function;

/** Page sizes and the connection shape shared by the admin lists (API_CONTRACT section 4: first 1 to 50, default 20). */
final class AdminPaging {

    static final int DEFAULT_SIZE = 20;
    static final int MAX_SIZE = 50;

    private AdminPaging() {}

    /** One edge of a connection. */
    record Edge<T>(String cursor, T node) {}

    /** A connection: the edges of the page and the paging state. */
    record Connection<T>(List<Edge<T>> edges, PageInfoView pageInfo) {}

    /** The validated page size. */
    static int size(Integer first) {
        int size = first == null ? DEFAULT_SIZE : first;
        if (size < 1 || size > MAX_SIZE) {
            throw new ValidationFailedException("first", "Range");
        }
        return size;
    }

    /** The decoded cursor; null or empty is the start, a malformed one is {@code VALIDATION_FAILED} on {@code after}. */
    static TimeIdCursor cursor(String after) {
        return TimeIdCursor.decode(after);
    }

    /** A connection of rows ordered by a time and an id, as every admin list is. */
    static <R, T> Connection<T> connection(List<R> rows, boolean hasNext, Function<R, Instant> time,
            Function<R, java.util.UUID> id, Function<R, T> node) {
        List<Edge<T>> edges = rows.stream()
                .map(row -> new Edge<>(TimeIdCursor.of(time.apply(row), id.apply(row)).encode(), node.apply(row))).toList();
        return new Connection<>(edges, new PageInfoView(hasNext, edges.isEmpty() ? null : edges.get(edges.size() - 1).cursor()));
    }
}
