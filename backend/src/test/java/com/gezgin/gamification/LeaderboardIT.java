package com.gezgin.gamification;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The four leaderboard views (BR-10, PRD section 21), through the real GraphQL layer on PostgreSQL. */
class LeaderboardIT extends LeaderboardTestBase {

    private List<String> ids(GraphQlResponse response) {
        return response.path("$.data.leaderboard.edges[*].node.user.id");
    }

    private void ok(GraphQlResponse response) {
        assertThat(response.value("$.errors")).as(response.body()).isNull();
    }

    // ---- the four views (BR-10.1, BR-10.2, BR-10.3) -------------------------------------------

    @Test
    void theFourViewsRankByTheirOwnScoreAndFriendsAreTheApprovedFolloweesPlusTheViewer_BR10_1_BR10_2_BR10_3() {
        TestUser viewer = createSignedInUser();
        TestUser a = scorer(300, JANUARY);
        TestUser b = scorer(200, JANUARY);
        TestUser c = scorer(100, JANUARY);
        // A scores little this month but a lot overall; the viewer has points in both.
        month(viewer, "2026-01", 150, JANUARY);
        total(viewer, 150, JANUARY);
        TestUser veteran = createSignedInUser();
        month(veteran, "2026-01", 10, JANUARY);
        total(veteran, 1000, JANUARY);
        // Points of another month never count for this month.
        TestUser lastMonth = createSignedInUser();
        month(lastMonth, "2025-12", 999, JANUARY);
        total(lastMonth, 999, JANUARY);
        follow(viewer, b);
        follow(viewer, veteran);
        // A pending request is not a follow (BR-10.2).
        jdbc.update("INSERT INTO follow_request (requester_id, target_id, created_at) VALUES (?, ?, now())", viewer.id(), a.id());

        GraphQlResponse globalMonth = board(viewer, "GLOBAL", "THIS_MONTH");
        GraphQlResponse globalAll = board(viewer, "GLOBAL", "ALL_TIME");
        GraphQlResponse friendsMonth = board(viewer, "FRIENDS", "THIS_MONTH");
        GraphQlResponse friendsAll = board(viewer, "FRIENDS", "ALL_TIME");

        ok(globalMonth);
        assertThat(ids(globalMonth)).containsExactly(a.id().toString(), b.id().toString(), viewer.id().toString(),
                c.id().toString(), veteran.id().toString());
        assertThat(ranks(globalMonth)).containsExactly(1, 2, 3, 4, 5);
        assertThat((String) globalMonth.path("$.data.leaderboard.month")).isEqualTo("2026-01");
        assertThat((String) globalMonth.path("$.data.leaderboard.audience")).isEqualTo("GLOBAL");
        assertThat((String) globalMonth.path("$.data.leaderboard.period")).isEqualTo("THIS_MONTH");
        assertThat((Integer) globalMonth.path("$.data.leaderboard.viewer.rank")).isEqualTo(3);

        assertThat(ids(globalAll)).containsExactly(veteran.id().toString(), lastMonth.id().toString(), a.id().toString(),
                b.id().toString(), viewer.id().toString(), c.id().toString());
        assertThat((Object) globalAll.path("$.data.leaderboard.month")).isNull();
        assertThat((Integer) globalAll.path("$.data.leaderboard.viewer.rank")).isEqualTo(5);

        assertThat(ids(friendsMonth)).containsExactly(b.id().toString(), viewer.id().toString(), veteran.id().toString());
        assertThat(ranks(friendsMonth)).containsExactly(1, 2, 3);
        assertThat((Integer) friendsMonth.path("$.data.leaderboard.viewer.rank")).isEqualTo(2);
        assertThat(ids(friendsAll)).containsExactly(veteran.id().toString(), b.id().toString(), viewer.id().toString());
        assertThat((Integer) friendsAll.path("$.data.leaderboard.viewer.rank")).isEqualTo(3);
        assertThat((Integer) friendsAll.path("$.data.leaderboard.viewer.points")).isEqualTo(150);
    }

    @Test
    void usersWithZeroPointsInThePeriodAreNotRanked_BR10_3() {
        TestUser viewer = createSignedInUser();
        TestUser scorer = scorer(40, JANUARY);
        TestUser zeroMonth = createSignedInUser();
        month(zeroMonth, "2026-01", 0, JANUARY);
        total(zeroMonth, 70, JANUARY);
        TestUser none = createSignedInUser();

        GraphQlResponse month = board(viewer, "GLOBAL", "THIS_MONTH");
        GraphQlResponse all = board(viewer, "GLOBAL", "ALL_TIME");

        assertThat(ids(month)).containsExactly(scorer.id().toString());
        assertThat(ids(all)).containsExactly(zeroMonth.id().toString(), scorer.id().toString());
        assertThat(ids(month)).doesNotContain(none.id().toString());
        assertThat((Boolean) month.path("$.data.leaderboard.viewer.isRanked")).isFalse();
    }

    @Test
    void aMonthWithoutPointsAndFriendsWithoutPointsGiveAnEmptyPageNotAnError_BR10_3() {
        TestUser viewer = createSignedInUser();
        TestUser friend = createSignedInUser();
        follow(viewer, friend);

        for (String audience : List.of("GLOBAL", "FRIENDS")) {
            for (String period : List.of("THIS_MONTH", "ALL_TIME")) {
                GraphQlResponse response = board(viewer, audience, period);

                ok(response);
                assertThat(ids(response)).as(audience + "/" + period).isEmpty();
                assertThat((Boolean) response.path("$.data.leaderboard.pageInfo.hasNextPage")).isFalse();
                assertThat((Object) response.path("$.data.leaderboard.pageInfo.endCursor")).isNull();
            }
        }
    }

    // ---- tie-break and dense ranks (BR-10.4, BR-10.5) -----------------------------------------

    @Test
    void equalPointsAreOrderedByTheEarlierTimeThenTheLowerUserId_BR10_4_BR10_5() {
        TestUser viewer = createSignedInUser();
        TestUser latest = scorer(100, JANUARY.plusSeconds(60));
        TestUser earliest = scorer(100, JANUARY);
        TestUser sameTimeOne = scorer(100, JANUARY.plusSeconds(30));
        TestUser sameTimeTwo = scorer(100, JANUARY.plusSeconds(30));
        TestUser sameTimeThree = scorer(100, JANUARY.plusSeconds(30));
        TestUser higher = scorer(101, JANUARY.plusSeconds(600));
        List<String> sameTime = sortedByIdText(List.of(sameTimeOne, sameTimeTwo, sameTimeThree));

        for (String period : List.of("THIS_MONTH", "ALL_TIME")) {
            GraphQlResponse response = board(viewer, "GLOBAL", period);

            List<String> expected = new ArrayList<>();
            expected.add(higher.id().toString());
            expected.add(earliest.id().toString());
            expected.addAll(sameTime);
            expected.add(latest.id().toString());
            assertThat(ids(response)).as(period).containsExactlyElementsOf(expected);
            // Dense positions without shared ranks, even for equal points.
            assertThat(ranks(response)).containsExactly(1, 2, 3, 4, 5, 6);
        }
    }

    @Test
    void theTieBreakTimeKeepsMicrosecondPrecisionAcrossPages_BR10_4() {
        TestUser viewer = createSignedInUser();
        Instant base = JANUARY;
        List<TestUser> users = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            users.add(scorer(50, base.plusNanos(i * 1_000L)));
        }

        List<String> seen = new ArrayList<>();
        String after = null;
        boolean more;
        do {
            GraphQlResponse page = board(viewer, "GLOBAL", "THIS_MONTH", 2, after);
            ok(page);
            seen.addAll(ids(page));
            after = page.path("$.data.leaderboard.pageInfo.endCursor");
            more = page.path("$.data.leaderboard.pageInfo.hasNextPage");
        } while (more);

        assertThat(seen).containsExactlyElementsOf(users.stream().map(u -> u.id().toString()).toList());
    }

    // ---- paging and the viewer row (BR-10.6) ---------------------------------------------------

    @Test
    void pagesCoverTheRankingOnceAndTheViewerEntryIsInEveryResponse_BR10_5_BR10_6() {
        TestUser viewer = createSignedInUser();
        List<TestUser> ranked = new ArrayList<>();
        for (int i = 0; i < 23; i++) {
            ranked.add(scorer(1000 - i * 10, JANUARY));
        }
        // The viewer (855 points) is rank 16, behind the 15 users with 1000 down to 860: below the first pages.
        month(viewer, "2026-01", 1000 - 14 * 10 - 5, JANUARY);
        total(viewer, 1000 - 14 * 10 - 5, JANUARY);

        List<Integer> allRanks = new ArrayList<>();
        List<String> allIds = new ArrayList<>();
        String after = null;
        int pages = 0;
        boolean viewerSeenAsEdge = false;
        do {
            GraphQlResponse page = board(viewer, "GLOBAL", "THIS_MONTH", 7, after);
            ok(page);
            pages++;
            allRanks.addAll(ranks(page));
            allIds.addAll(ids(page));
            viewerSeenAsEdge |= ids(page).contains(viewer.id().toString());
            // BR-10.6: whatever page was asked for, the viewer's own rank and points are there.
            assertThat((Boolean) page.path("$.data.leaderboard.viewer.isRanked")).isTrue();
            assertThat((Integer) page.path("$.data.leaderboard.viewer.rank")).isEqualTo(16);
            assertThat((Integer) page.path("$.data.leaderboard.viewer.points")).isEqualTo(1000 - 14 * 10 - 5);
            after = page.path("$.data.leaderboard.pageInfo.endCursor");
            boolean more = page.path("$.data.leaderboard.pageInfo.hasNextPage");
            assertThat(more).isEqualTo(pages < 4);
            if (!more) {
                after = null;
            }
        } while (after != null && pages < 10);

        assertThat(pages).isEqualTo(4);
        assertThat(allRanks).containsExactlyElementsOf(java.util.stream.IntStream.rangeClosed(1, 24).boxed().toList());
        assertThat(allIds).doesNotHaveDuplicates().hasSize(24);
        assertThat(viewerSeenAsEdge).as("the viewer is also an edge when their rank falls on a page").isTrue();
        assertThat(allIds.get(15)).isEqualTo(viewer.id().toString());
    }

    @Test
    void anUnrankedViewerGetsAnEntryWithNoRankAndZeroPoints_BR10_6() {
        TestUser viewer = createSignedInUser();
        scorer(10, JANUARY);

        GraphQlResponse response = board(viewer, "GLOBAL", "ALL_TIME");

        assertThat((Boolean) response.path("$.data.leaderboard.viewer.isRanked")).isFalse();
        assertThat((Object) response.path("$.data.leaderboard.viewer.rank")).isNull();
        assertThat((Integer) response.path("$.data.leaderboard.viewer.points")).isZero();
    }

    @Test
    void theDefaultPageIsTheBr2SettingAndTheSizeAndCursorAreValidated() {
        TestUser viewer = createSignedInUser();
        for (int i = 0; i < 25; i++) {
            scorer(10 + i, JANUARY);
        }

        // BR-2 leaderboard.pageSize (default 50) is the default page, read on every request and clamped to 1..50.
        GraphQlResponse defaults = board(viewer, "GLOBAL", "THIS_MONTH");
        assertThat(ids(defaults)).hasSize(25);
        assertThat((Boolean) defaults.path("$.data.leaderboard.pageInfo.hasNextPage")).isFalse();
        settings.set(com.gezgin.common.settings.Settings.LEADERBOARD_PAGE_SIZE, 10, null);
        GraphQlResponse ten = board(viewer, "GLOBAL", "THIS_MONTH");
        assertThat(ids(ten)).hasSize(10);
        assertThat((Boolean) ten.path("$.data.leaderboard.pageInfo.hasNextPage")).isTrue();
        settings.set(com.gezgin.common.settings.Settings.LEADERBOARD_PAGE_SIZE, 500, null);
        assertThat(ids(board(viewer, "GLOBAL", "THIS_MONTH"))).as("clamped to the contract maximum of 50").hasSize(25);
        settings.set(com.gezgin.common.settings.Settings.LEADERBOARD_PAGE_SIZE, 0, null);
        assertThat(ids(board(viewer, "GLOBAL", "THIS_MONTH"))).as("clamped to at least 1").hasSize(1);
        // An explicit first is still validated against 1..50 whatever the setting.
        assertThat(ids(board(viewer, "GLOBAL", "THIS_MONTH", 50, null))).hasSize(25);
        assertThat(board(viewer, "GLOBAL", "THIS_MONTH", 0, null).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(board(viewer, "GLOBAL", "THIS_MONTH", 51, null).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(board(viewer, "GLOBAL", "THIS_MONTH", 5, "not-a-cursor").errorCode()).isEqualTo("VALIDATION_FAILED");
        // A cursor of another shape (a time cursor, a forged rank) is a malformed cursor too.
        String timeCursor = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(("t1|0|" + UUID.randomUUID()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertThat(board(viewer, "GLOBAL", "THIS_MONTH", 5, timeCursor).errorCode()).isEqualTo("VALIDATION_FAILED");
        String forged = new com.gezgin.common.graphql.RankCursor(-5, "10:0", UUID.randomUUID().toString()).encode();
        assertThat(board(viewer, "GLOBAL", "THIS_MONTH", 5, forged).errorCode()).isEqualTo("VALIDATION_FAILED");
        String badKey = new com.gezgin.common.graphql.RankCursor(3, "x:y", UUID.randomUUID().toString()).encode();
        assertThat(board(viewer, "GLOBAL", "THIS_MONTH", 5, badKey).errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void aPageSizeGivenByVariableIsExplicitAndAnUnsuppliedOneFallsBackToTheSetting() {
        TestUser viewer = createSignedInUser();
        for (int i = 0; i < 12; i++) {
            scorer(10 + i, JANUARY);
        }
        settings.set(com.gezgin.common.settings.Settings.LEADERBOARD_PAGE_SIZE, 4, null);
        String query = "query($n: Int) { leaderboard(audience: GLOBAL, period: ALL_TIME, first: $n) { edges { rank: node { rank } } } }";

        GraphQlResponse given = graphql(query, java.util.Map.of("n", 3), token(viewer));
        GraphQlResponse missing = graphql(query, java.util.Map.of(), token(viewer));

        assertThat((List<?>) given.path("$.data.leaderboard.edges")).hasSize(3);
        assertThat((List<?>) missing.path("$.data.leaderboard.edges")).hasSize(4);
    }

    @Test
    void thePageAfterACursorContinuesTheRanksEvenWhenTheRowOfTheCursorIsGone_BR10_5() {
        TestUser viewer = createSignedInUser();
        List<TestUser> users = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            users.add(scorer(100 - i, JANUARY));
        }
        GraphQlResponse first = board(viewer, "GLOBAL", "THIS_MONTH", 3, null);
        String after = first.path("$.data.leaderboard.pageInfo.endCursor");
        // The user of the cursor's row loses their points before the next page is asked for.
        month(users.get(2), "2026-01", 0, JANUARY);

        GraphQlResponse second = board(viewer, "GLOBAL", "THIS_MONTH", 3, after);

        assertThat(ids(second)).containsExactly(users.get(3).id().toString(), users.get(4).id().toString(),
                users.get(5).id().toString());
        assertThat(ranks(second)).containsExactly(4, 5, 6);
    }

    // ---- exclusions (BR-10.7) -------------------------------------------------------------------

    @Test
    void suspendedUsersNeverAppearAndBlockedPairsAreOmittedWithoutAGapInTheRanks_BR10_7() {
        TestUser viewer = createSignedInUser();
        TestUser top = scorer(500, JANUARY);
        TestUser suspended = scorer(450, JANUARY);
        TestUser blockedByViewer = scorer(400, JANUARY);
        TestUser blocksViewer = scorer(350, JANUARY);
        TestUser unverified = scorer(320, JANUARY);
        TestUser visible = scorer(300, JANUARY);
        month(viewer, "2026-01", 100, JANUARY);
        total(viewer, 100, JANUARY);
        suspend(suspended);
        block(viewer, blockedByViewer);
        block(blocksViewer, viewer);
        jdbc.update("UPDATE user_account SET email_verified_at = NULL WHERE id = ?", unverified.id());
        for (TestUser u : List.of(top, suspended, blockedByViewer, blocksViewer, unverified, visible)) {
            follow(viewer, u);
        }

        for (String audience : List.of("GLOBAL", "FRIENDS")) {
            for (String period : List.of("THIS_MONTH", "ALL_TIME")) {
                GraphQlResponse response = board(viewer, audience, period);

                ok(response);
                assertThat(ids(response)).as(audience + "/" + period)
                        .containsExactly(top.id().toString(), visible.id().toString(), viewer.id().toString());
                // Dense over what the viewer sees: no gap where the hidden users were, and the viewer's own rank agrees.
                assertThat(ranks(response)).containsExactly(1, 2, 3);
                assertThat((Integer) response.path("$.data.leaderboard.viewer.rank")).isEqualTo(3);
                assertThat(response.body()).doesNotContain(suspended.id().toString())
                        .doesNotContain(blockedByViewer.id().toString()).doesNotContain(blocksViewer.id().toString())
                        .doesNotContain(unverified.id().toString());
            }
        }
    }

    @Test
    void theBlockedUserDoesNotSeeTheBlockerEitherAndTheRanksOfTwoViewersMayDiffer_BR10_7() {
        TestUser a = scorer(300, JANUARY);
        TestUser b = scorer(200, JANUARY);
        TestUser c = scorer(100, JANUARY);
        block(b, c);

        GraphQlResponse seenByC = board(c, "GLOBAL", "ALL_TIME");
        GraphQlResponse seenByA = board(a, "GLOBAL", "ALL_TIME");

        assertThat(ids(seenByC)).containsExactly(a.id().toString(), c.id().toString());
        assertThat((Integer) seenByC.path("$.data.leaderboard.viewer.rank")).isEqualTo(2);
        assertThat(ids(seenByA)).containsExactly(a.id().toString(), b.id().toString(), c.id().toString());
        assertThat((Integer) seenByA.path("$.data.leaderboard.viewer.rank")).isEqualTo(1);
    }

    @Test
    void aBlockMadeBetweenPagesNeverLeaksThroughAGapOrAShiftedRank_BR10_7() {
        TestUser viewer = createSignedInUser();
        List<TestUser> users = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            users.add(scorer(100 - i, JANUARY));
        }
        GraphQlResponse first = board(viewer, "GLOBAL", "THIS_MONTH", 3, null);
        String after = first.path("$.data.leaderboard.pageInfo.endCursor");
        block(users.get(4), viewer);

        GraphQlResponse second = board(viewer, "GLOBAL", "THIS_MONTH", 3, after);

        assertThat(ids(second)).containsExactly(users.get(3).id().toString(), users.get(5).id().toString(),
                users.get(6).id().toString());
        assertThat(ranks(second)).containsExactly(4, 5, 6);
    }

    // ---- private accounts and the special badge (BR-10.8, BR-10.9) -----------------------------

    @Test
    void aPrivateAccountIsARowWithBasicIdentityAndNoBadgeUnlessTheViewerFollowsIt_BR10_8_BR10_9() {
        TestUser viewer = createSignedInUser();
        TestUser privateUser = scorer(200, JANUARY);
        makePrivate(privateUser);
        winnerBadge(privateUser, "MONTHLY_CHAMPION", "2025-12", JANUARY.minus(Duration.ofDays(20)));
        TestUser publicUser = scorer(100, JANUARY);
        winnerBadge(publicUser, "MONTHLY_CHAMPION", "2025-12", JANUARY.minus(Duration.ofDays(20)));

        GraphQlResponse stranger = board(viewer, "GLOBAL", "THIS_MONTH");

        assertThat(ids(stranger)).containsExactly(privateUser.id().toString(), publicUser.id().toString());
        assertThat((List<Boolean>) stranger.path("$.data.leaderboard.edges[*].node.user.isContentHidden"))
                .containsExactly(true, false);
        assertThat((List<Boolean>) stranger.path("$.data.leaderboard.edges[*].node.user.isPrivate")).containsExactly(true, false);
        assertThat((Object) stranger.path("$.data.leaderboard.edges[0].node.specialBadge")).isNull();
        assertThat((String) stranger.path("$.data.leaderboard.edges[1].node.specialBadge.badge.code")).isEqualTo("MONTHLY_CHAMPION");

        follow(viewer, privateUser);
        GraphQlResponse follower = board(viewer, "GLOBAL", "THIS_MONTH");

        assertThat((String) follower.path("$.data.leaderboard.edges[0].node.specialBadge.badge.code")).isEqualTo("MONTHLY_CHAMPION");
        assertThat((Boolean) follower.path("$.data.leaderboard.edges[0].node.user.isContentHidden")).isFalse();
    }

    @Test
    void theSpecialBadgeIsTheMostRecentMonthlyWinnerBadgeAndTheViewerSeesTheirOwn_BR10_9() {
        TestUser viewer = createSignedInUser();
        month(viewer, "2026-01", 50, JANUARY);
        total(viewer, 50, JANUARY);
        winnerBadge(viewer, "MONTHLY_THIRD", "2025-11", JANUARY.minus(Duration.ofDays(60)));
        TestUser user = scorer(100, JANUARY);
        winnerBadge(user, "MONTHLY_CHAMPION", "2025-10", JANUARY.minus(Duration.ofDays(90)));
        winnerBadge(user, "MONTHLY_SECOND", "2025-12", JANUARY.minus(Duration.ofDays(20)));
        TestUser sameMonth = scorer(90, JANUARY);
        winnerBadge(sameMonth, "MONTHLY_THIRD", "2025-12", JANUARY.minus(Duration.ofDays(20)));
        winnerBadge(sameMonth, "MONTHLY_CHAMPION", "2025-12", JANUARY.minus(Duration.ofDays(20)));
        TestUser none = scorer(80, JANUARY);

        GraphQlResponse response = board(viewer, "GLOBAL", "THIS_MONTH");

        assertThat(ids(response)).containsExactly(user.id().toString(), sameMonth.id().toString(), none.id().toString(),
                viewer.id().toString());
        assertThat((String) response.path("$.data.leaderboard.edges[0].node.specialBadge.badge.code")).isEqualTo("MONTHLY_SECOND");
        assertThat((String) response.path("$.data.leaderboard.edges[0].node.specialBadge.month")).isEqualTo("2025-12");
        assertThat((Boolean) response.path("$.data.leaderboard.edges[0].node.specialBadge.isEarned")).isTrue();
        // The same month: the best rank wins.
        assertThat((String) response.path("$.data.leaderboard.edges[1].node.specialBadge.badge.code")).isEqualTo("MONTHLY_CHAMPION");
        assertThat((Object) response.path("$.data.leaderboard.edges[2].node.specialBadge")).isNull();
        // The viewer's own entry and own row carry the viewer's badge.
        assertThat((String) response.path("$.data.leaderboard.viewer.specialBadge.badge.code")).isEqualTo("MONTHLY_THIRD");
        assertThat((String) response.path("$.data.leaderboard.edges[3].node.specialBadge.badge.code")).isEqualTo("MONTHLY_THIRD");
        assertThat((String) response.path("$.data.leaderboard.edges[0].node.specialBadge.badge.name")).contains("Aralık 2025");
    }

    // ---- month rollover (BR-1.2, BR-11.5) -------------------------------------------------------

    @Test
    void theMonthRollsOverInTheAppTimeZoneAndAllTimeIsUntouched_BR1_2_BR11_5() {
        TestUser viewer = scorer(100, JANUARY);
        TestUser other = scorer(50, JANUARY);

        clock.set(Instant.parse("2026-01-31T20:59:59Z"));
        GraphQlResponse lastSecond = board(viewer, "GLOBAL", "THIS_MONTH");
        clock.set(Instant.parse("2026-01-31T21:00:00Z"));
        GraphQlResponse firstSecond = board(viewer, "GLOBAL", "THIS_MONTH");
        GraphQlResponse allTime = board(viewer, "GLOBAL", "ALL_TIME");

        assertThat(ids(lastSecond)).containsExactly(viewer.id().toString(), other.id().toString());
        assertThat((String) lastSecond.path("$.data.leaderboard.month")).isEqualTo("2026-01");
        // Midnight in Istanbul: the new month starts from zero, nothing is reset overall.
        assertThat((String) firstSecond.path("$.data.leaderboard.month")).isEqualTo("2026-02");
        assertThat(ids(firstSecond)).isEmpty();
        assertThat((Boolean) firstSecond.path("$.data.leaderboard.viewer.isRanked")).isFalse();
        assertThat(ids(allTime)).containsExactly(viewer.id().toString(), other.id().toString());

        month(other, "2026-02", 7, Instant.parse("2026-02-01T09:00:00Z"));
        GraphQlResponse february = board(viewer, "GLOBAL", "THIS_MONTH");
        assertThat(ids(february)).containsExactly(other.id().toString());
    }

    // ---- scope -------------------------------------------------------------------------------

    @Test
    void theLeaderboardIsPrivateToTheCaller() {
        TestUser viewer = createSignedInUser();

        assertThat(graphql("{ leaderboard(audience: GLOBAL, period: ALL_TIME) { viewer { isRanked } } }").errorCode())
                .isEqualTo("UNAUTHENTICATED");
        assertThat(board(viewer, "GLOBAL", "ALL_TIME").errorCodeOrNull()).isNull();
    }
}
