package com.gezgin.checkin;

/** One line of a points breakdown: why, and how many points (the GraphQL type {@code PointLine}). */
public record PointLine(PointReason reason, int amount) {}
