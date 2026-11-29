package com.gezgin.common.graphql;

/** The {@code PageInfo} type shared by every connection (API_CONTRACT section 4). */
public record PageInfoView(boolean hasNextPage, String endCursor) {}
