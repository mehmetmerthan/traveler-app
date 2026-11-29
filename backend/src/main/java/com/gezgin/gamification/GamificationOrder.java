package com.gezgin.gamification;

/**
 * The order of the synchronous listeners of {@code CheckInCreated} and {@code CheckInDeleted} (D-060, BR-5): points first,
 * then badges, then challenges. Use these constants in {@code @Order}.
 */
public final class GamificationOrder {

    public static final int POINTS = 100;
    public static final int BADGES = 200;
    public static final int CHALLENGES = 300;

    private GamificationOrder() {}
}
