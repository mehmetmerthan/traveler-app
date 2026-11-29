package com.gezgin.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * The visibility matrix of BR-12.7 as one parameterized suite (BR-12.8, PRV-4, PRV-5): every data row against every
 * relationship column, through the real GraphQL and REST layers, with every column built from real rows (follows,
 * requests, blocks in each direction, a suspended account). The expectations are the table of the business rules, written
 * out below, not derived from the code under test.
 *
 * <p>BR-12.7 has five columns; the two "none or requested" columns are tried with a request and without one, the blocked
 * column in both directions, and the follower column for a public and a private account.
 */
class VisibilityMatrixIT extends SocialTestBase {

    /** What the viewer gets: the data, the "hidden" state, or an answer as if the user did not exist. */
    enum Outcome { YES, NO, NOT_FOUND }

    /** The five columns of BR-12.7. */
    enum BrColumn { SELF, FOLLOWER, PUBLIC, PRIVATE, BLOCKED }

    /** The relationships the suite builds, each belonging to one column of BR-12.7. */
    enum Relationship {
        SELF_PRIVATE(BrColumn.SELF),
        SELF_PUBLIC(BrColumn.SELF),
        FOLLOWER_OF_PRIVATE(BrColumn.FOLLOWER),
        FOLLOWER_OF_PUBLIC(BrColumn.FOLLOWER),
        NONE_OF_PUBLIC(BrColumn.PUBLIC),
        REQUESTED_OF_PUBLIC(BrColumn.PUBLIC),
        NONE_OF_PRIVATE(BrColumn.PRIVATE),
        REQUESTED_OF_PRIVATE(BrColumn.PRIVATE),
        VIEWER_BLOCKED_TARGET_PUBLIC(BrColumn.BLOCKED),
        VIEWER_BLOCKED_TARGET_PRIVATE_FOLLOWER(BrColumn.BLOCKED),
        TARGET_BLOCKED_VIEWER_PUBLIC(BrColumn.BLOCKED),
        TARGET_BLOCKED_VIEWER_PRIVATE(BrColumn.BLOCKED),
        BOTH_BLOCKED(BrColumn.BLOCKED),
        TARGET_SUSPENDED(BrColumn.BLOCKED);

        final BrColumn column;

        Relationship(BrColumn column) {
            this.column = column;
        }

        boolean targetPrivate() {
            return switch (this) {
                case SELF_PRIVATE, FOLLOWER_OF_PRIVATE, NONE_OF_PRIVATE, REQUESTED_OF_PRIVATE,
                        VIEWER_BLOCKED_TARGET_PRIVATE_FOLLOWER, TARGET_BLOCKED_VIEWER_PRIVATE -> true;
                default -> false;
            };
        }
    }

    /** The data rows of BR-12.7 (the count of earned badges is part of the basic profile; the badges and their progress are content). */
    enum Row { BASIC_PROFILE, CHECK_INS, CHECK_IN_DETAIL, PHOTOS, PLACE_CHECK_INS, VISIT_MAP, VISIT_STATISTICS,
        FOLLOWER_AND_FOLLOWING_LISTS, SOCIAL_LINKS, ACCOUNT_ONLY_DATA, BADGES, BADGE_PROGRESS,
        STATISTICS }

    private static final Outcome Y = Outcome.YES;
    private static final Outcome N = Outcome.NO;
    private static final Outcome NF = Outcome.NOT_FOUND;

    /** BR-12.7, column order SELF, FOLLOWER, PUBLIC, PRIVATE, BLOCKED. */
    private static final Map<Row, Outcome[]> TABLE = new EnumMap<>(Row.class);

    static {
        TABLE.put(Row.BASIC_PROFILE, new Outcome[] {Y, Y, Y, Y, NF});
        TABLE.put(Row.CHECK_INS, new Outcome[] {Y, Y, Y, N, NF});
        // "Earned badges and badge progress" is one line of BR-12.7; the suite reads the earned list and the progress separately.
        TABLE.put(Row.BADGES, new Outcome[] {Y, Y, Y, N, NF});
        TABLE.put(Row.BADGE_PROGRESS, new Outcome[] {Y, Y, Y, N, NF});
        // P5-06: the travel statistics (BR-21.1) are content of the user.
        TABLE.put(Row.STATISTICS, new Outcome[] {Y, Y, Y, N, NF});
        TABLE.put(Row.CHECK_IN_DETAIL, new Outcome[] {Y, Y, Y, N, NF});
        TABLE.put(Row.PHOTOS, new Outcome[] {Y, Y, Y, N, NF});
        TABLE.put(Row.PLACE_CHECK_INS, new Outcome[] {Y, Y, Y, N, NF});
        TABLE.put(Row.VISIT_MAP, new Outcome[] {Y, Y, Y, N, NF});
        TABLE.put(Row.VISIT_STATISTICS, new Outcome[] {Y, Y, Y, N, NF});
        TABLE.put(Row.FOLLOWER_AND_FOLLOWING_LISTS, new Outcome[] {Y, Y, Y, N, NF});
        TABLE.put(Row.SOCIAL_LINKS, new Outcome[] {Y, Y, Y, N, NF});
        // Email, notification settings, blocked list and device data: the owner only. For everybody else the data is
        // not "hidden" or "not found", it is not part of any answer at all; the probe proves that and reports NO.
        TABLE.put(Row.ACCOUNT_ONLY_DATA, new Outcome[] {Y, N, N, N, N});
    }

    /** Rows whose "no" and "not found" cannot be told apart by design: a hidden item is simply absent (D-060). */
    private static final List<Row> ABSENT_IS_BOTH = List.of(Row.CHECK_IN_DETAIL, Row.PHOTOS, Row.PLACE_CHECK_INS);

    @Autowired
    VisibilityPolicy policy;

    @Autowired
    JdbcClient sql;

    static Stream<Arguments> cases() {
        return Stream.of(Relationship.values()).flatMap(relationship ->
                Stream.of(Row.values()).map(row -> Arguments.of(relationship, row)));
    }

    static Stream<Arguments> relationships() {
        return Stream.of(Relationship.values()).map(Arguments::of);
    }

    // ---- the world of one case ----------------------------------------------------------------

    private record World(Relationship relationship, TestUser viewer, TestUser target, UUID place, Posted post,
            String avatarUrl, TestUser friend) {

        /** The blocked list shows the avatar of a user the viewer blocked, so exactly then it is served though the user is absent. */
        boolean avatarServedToTheBlocker() {
            return relationship == Relationship.VIEWER_BLOCKED_TARGET_PUBLIC
                    || relationship == Relationship.VIEWER_BLOCKED_TARGET_PRIVATE_FOLLOWER;
        }
    }

    /**
     * The target has an avatar, a check-in with a photo, a social link, and a follower who is also followed back (so the
     * lists have something to show); then the relationship is built from rows.
     */
    private World build(Relationship relationship) {
        TestUser target = createSignedInUser();
        TestUser viewer = relationship.column == BrColumn.SELF ? target : createSignedInUser();
        TestUser friend = createSignedInUser();
        UUID place = place();
        String avatar = setAvatar(target);
        Posted post = checkInWithPhoto(target, place);
        jdbc.update("INSERT INTO social_link (id, user_id, platform, url) VALUES (?, ?, 'WEBSITE', 'https://example.com')",
                UUID.randomUUID(), target.id());
        jdbc.update("INSERT INTO earned_badge (id, user_id, badge_id, earned_at) SELECT ?, ?, id, now() FROM badge WHERE code = 'CITY_ISTANBUL'"
                + " ON CONFLICT ON CONSTRAINT uq_earned_badge DO NOTHING",
                UUID.randomUUID(), target.id());
        arrangeFollow(friend, target);
        arrangeFollow(target, friend);
        if (relationship.targetPrivate()) {
            makePrivate(target);
        }
        switch (relationship) {
            case FOLLOWER_OF_PRIVATE, FOLLOWER_OF_PUBLIC -> arrangeFollow(viewer, target);
            case REQUESTED_OF_PUBLIC, REQUESTED_OF_PRIVATE -> arrangeRequest(viewer, target);
            case VIEWER_BLOCKED_TARGET_PUBLIC -> arrangeBlock(viewer, target);
            case VIEWER_BLOCKED_TARGET_PRIVATE_FOLLOWER -> {
                arrangeFollow(viewer, target);
                arrangeBlock(viewer, target);
            }
            case TARGET_BLOCKED_VIEWER_PUBLIC, TARGET_BLOCKED_VIEWER_PRIVATE -> arrangeBlock(target, viewer);
            case BOTH_BLOCKED -> {
                arrangeBlock(viewer, target);
                arrangeBlock(target, viewer);
            }
            case TARGET_SUSPENDED -> suspend(target);
            default -> { }
        }
        return new World(relationship, viewer, target, place, post, avatar, friend);
    }

    // ---- the suite ----------------------------------------------------------------------------

    @ParameterizedTest(name = "{1} of a user, viewer relationship {0}")
    @MethodSource("cases")
    void everyDataRowForEveryRelationship_BR12_7(Relationship relationship, Row row) {
        World world = build(relationship);
        Outcome expected = TABLE.get(row)[relationship.column.ordinal()];

        Outcome observed = probe(row, world);

        if (ABSENT_IS_BOTH.contains(row) && expected != Outcome.YES) {
            assertThat(observed).as("%s / %s: absent", row, relationship).isNotEqualTo(Outcome.YES);
        } else {
            assertThat(observed).as("%s / %s", row, relationship).isEqualTo(expected);
        }
    }

    private Outcome probe(Row row, World w) {
        String target = w.target().id().toString();
        String viewerToken = token(w.viewer());
        return switch (row) {
            case BASIC_PROFILE -> basicProfile(w);
            case CHECK_INS -> {
                GraphQlResponse r = graphql("""
                        query($u: ID!) { userCheckIns(userId: $u) { edges { node { id caption photos { url } } } } }""",
                        Map.of("u", target), viewerToken);
                yield list(r, "userCheckIns", w.post().checkInId().toString());
            }
            case CHECK_IN_DETAIL -> {
                GraphQlResponse r = graphql("{ checkIn(id: \"%s\") { id caption photos { url } author { id } } }"
                        .formatted(w.post().checkInId()), viewerToken);
                yield r.errorCodeOrNull() != null ? notFoundOrFail(r) : exactly(r.path("$.data.checkIn.id"), w.post().checkInId());
            }
            case PHOTOS -> download(viewerToken, w.post().photoUrl()).status() == 200 ? Outcome.YES : Outcome.NOT_FOUND;
            case PLACE_CHECK_INS -> {
                GraphQlResponse r = graphql("{ placeCheckIns(placeId: \"%s\") { edges { node { id } } } }"
                        .formatted(w.place()), viewerToken);
                assertThat(r.value("$.errors")).as(r.body()).isNull();
                List<String> ids = r.path("$.data.placeCheckIns.edges[*].node.id");
                yield ids.contains(w.post().checkInId().toString()) ? Outcome.YES : Outcome.NOT_FOUND;
            }
            case VISIT_MAP -> {
                GraphQlResponse r = graphql("{ visitedPlaces(userId: \"%s\") { placeId name visitCount } }".formatted(target),
                        viewerToken);
                yield list(r, "visitedPlaces", w.place().toString(), "placeId");
            }
            case VISIT_STATISTICS -> {
                GraphQlResponse r = graphql("{ visitedRegions(userId: \"%s\") { cities { key } countries { countryCode } } }"
                        .formatted(target), viewerToken);
                if (r.errorCodeOrNull() != null) {
                    yield notFoundOrFail(r);
                }
                List<String> countries = r.path("$.data.visitedRegions.countries[*].countryCode");
                yield countries.contains("TR") ? Outcome.YES : Outcome.NO;
            }
            case FOLLOWER_AND_FOLLOWING_LISTS -> {
                GraphQlResponse followers = people("followers", w.viewer(), w.target(), null, null);
                GraphQlResponse following = people("following", w.viewer(), w.target(), null, null);
                Outcome a = connection(followers, "followers", w.friend().id().toString());
                Outcome b = connection(following, "following", w.friend().id().toString());
                assertThat(a).as("followers and following agree").isEqualTo(b);
                yield a;
            }
            case SOCIAL_LINKS -> {
                GraphQlResponse r = user(w.viewer(), w.target());
                if (r.errorCodeOrNull() != null) {
                    yield notFoundOrFail(r);
                }
                GraphQlResponse links = graphql("{ user(id: \"%s\") { socialLinks { platform url } isContentHidden } }"
                        .formatted(target), viewerToken);
                List<String> urls = links.path("$.data.user.socialLinks[*].url");
                yield urls.contains("https://example.com") ? Outcome.YES : Outcome.NO;
            }
            case BADGES -> {
                GraphQlResponse r = graphql("query($u: ID!) { badgeCollection(userId: $u) { badges { badge { code } isEarned earnedAt }"
                        + " monthlyBadges { month } isContentHidden } }", Map.of("u", target), viewerToken);
                if (r.errorCodeOrNull() != null) {
                    yield notFoundOrFail(r);
                }
                List<String> earned = r.path("$.data.badgeCollection.badges[?(@.isEarned == true)].badge.code");
                boolean hidden = r.path("$.data.badgeCollection.isContentHidden");
                if (earned.contains("CITY_ISTANBUL")) {
                    assertThat(hidden).isFalse();
                    yield Outcome.YES;
                }
                assertThat(hidden).as("an empty list says why").isTrue();
                yield emptyOrFail(r.path("$.data.badgeCollection.badges[*].badge.code"));
            }
            case BADGE_PROGRESS -> {
                String badge = jdbc.queryForObject("SELECT id::text FROM badge WHERE code = 'CITY_ISTANBUL'", String.class);
                GraphQlResponse r = graphql("query($id: ID!, $u: ID) { badge(id: $id, userId: $u) { isEarned earnedAt"
                        + " progress { current target } isContentHidden } }", Map.of("id", badge, "u", target), viewerToken);
                if (r.errorCodeOrNull() != null) {
                    yield notFoundOrFail(r);
                }
                if (r.path("$.data.badge.progress") != null) {
                    assertThat((Boolean) r.path("$.data.badge.isEarned")).isTrue();
                    assertThat((Integer) r.path("$.data.badge.progress.current")).isEqualTo(1);
                    yield Outcome.YES;
                }
                assertThat((Boolean) r.path("$.data.badge.isContentHidden")).isTrue();
                assertThat((Boolean) r.path("$.data.badge.isEarned")).isFalse();
                assertThat((Object) r.path("$.data.badge.earnedAt")).isNull();
                yield Outcome.NO;
            }
            case STATISTICS -> {
                GraphQlResponse r = graphql("query($u: ID!) { userStatistics(userId: $u) { totalCheckIns uniquePlaces longestStreakDays"
                        + " mostVisitedPlace { place { id } visitCount } mostVisitedCity { key } provinces { visited total } } }",
                        Map.of("u", target), viewerToken);
                if (r.errorCodeOrNull() != null) {
                    yield notFoundOrFail(r);
                }
                if (r.path("$.data.userStatistics") == null) {
                    assertThat(r.body()).as("hidden statistics leak nothing").doesNotContain(w.place().toString());
                    yield Outcome.NO;
                }
                assertThat((Integer) r.path("$.data.userStatistics.totalCheckIns")).isEqualTo(1);
                assertThat((String) r.path("$.data.userStatistics.mostVisitedPlace.place.id")).isEqualTo(w.place().toString());
                yield Outcome.YES;
            }
            case ACCOUNT_ONLY_DATA -> {
                // No field of User holds the email or settings (the schema rejects it), and the account reads of another
                // user's token never return the target's email.
                GraphQlResponse invalid = graphql("{ user(id: \"%s\") { email } }".formatted(target), viewerToken);
                assertThat(invalid.errorCodeOrNull()).isEqualTo("VALIDATION_FAILED");
                GraphQlResponse me = graphql("{ me { id email } }", viewerToken);
                String targetEmail = jdbc.queryForObject("SELECT email FROM user_account WHERE id = ?", String.class,
                        w.target().id());
                yield targetEmail.equals(me.path("$.data.me.email")) ? Outcome.YES : Outcome.NO;
            }
        };
    }

    private Outcome basicProfile(World w) {
        GraphQlResponse r = user(w.viewer(), w.target());
        if (r.errorCodeOrNull() != null) {
            Outcome outcome = notFoundOrFail(r);
            // The avatar of a user who does not exist for the viewer is not served either, except to the user who blocked
            // them: the blocked list (BlockedUser.avatar) shows it.
            assertThat(download(token(w.viewer()), w.avatarUrl()).status()).as("avatar of a missing user")
                    .isEqualTo(w.avatarServedToTheBlocker() ? 200 : 404);
            return outcome;
        }
        assertThat((String) r.path("$.data.user.username")).isNotBlank();
        assertThat((Boolean) r.path("$.data.user.isPrivate"))
                .isEqualTo(jdbc.queryForObject("SELECT is_private FROM user_profile WHERE user_id = ?", Boolean.class,
                        w.target().id()));
        assertThat((Integer) r.path("$.data.user.followersCount")).isNotNull();
        assertThat((Integer) r.path("$.data.user.checkInsCount")).isNotNull();
        assertThat(download(token(w.viewer()), w.avatarUrl()).status()).as("avatar of a visible user").isEqualTo(200);
        return Outcome.YES;
    }

    private static Outcome notFoundOrFail(GraphQlResponse r) {
        assertThat(r.errorCode()).as(r.body()).isEqualTo("NOT_FOUND");
        return Outcome.NOT_FOUND;
    }

    private static Outcome exactly(String actual, UUID expected) {
        assertThat(actual).isEqualTo(expected.toString());
        return Outcome.YES;
    }

    /** A list answer: not found, or the wanted id present (YES), or the list is empty (NO, hidden). */
    private static Outcome list(GraphQlResponse r, String field, String wanted) {
        if (r.errorCodeOrNull() != null) {
            return notFoundOrFail(r);
        }
        List<String> ids = r.path("$.data." + field + ".edges[*].node.id");
        return ids.contains(wanted) ? Outcome.YES : emptyOrFail(ids);
    }

    private static Outcome list(GraphQlResponse r, String field, String wanted, String idField) {
        if (r.errorCodeOrNull() != null) {
            return notFoundOrFail(r);
        }
        List<String> ids = r.path("$.data." + field + "[*]." + idField);
        return ids.contains(wanted) ? Outcome.YES : emptyOrFail(ids);
    }

    private static Outcome connection(GraphQlResponse r, String field, String wanted) {
        return list(r, field, wanted);
    }

    private static Outcome emptyOrFail(List<String> ids) {
        assertThat(ids).as("a hidden list is empty, not partial").isEmpty();
        return Outcome.NO;
    }

    // ---- the policy itself: lookups, batch form and SQL form agree with the table -------------------

    @ParameterizedTest(name = "decision for {0}")
    @MethodSource("relationships")
    void theLookupsTheBatchAndTheSqlPredicatesAllImplementTheTable_BR12_8(Relationship relationship) {
        World w = build(relationship);
        BrColumn column = relationship.column;
        boolean exists = column != BrColumn.BLOCKED;
        boolean contentVisible = exists && TABLE.get(Row.CHECK_INS)[column.ordinal()] == Outcome.YES;

        var single = policy.of(w.viewer().id(), w.target().id());
        var batch = policy.ofAll(w.viewer().id(), List.of(w.target().id(), w.friend().id(), UUID.randomUUID()));

        assertThat(single.isPresent()).as("exists for the viewer").isEqualTo(exists);
        assertThat(batch.containsKey(w.target().id())).as("batch: exists for the viewer").isEqualTo(exists);
        assertThat(batch).as("the friend is visible, the unknown id is absent").hasSize(exists ? 2 : 1)
                .containsKey(w.friend().id());
        if (exists) {
            assertThat(single.get().canSeeContent()).isEqualTo(contentVisible);
            assertThat(batch.get(w.target().id())).isEqualTo(single.get());
            assertThat(single.get().relationship()).isEqualTo(switch (relationship) {
                case SELF_PRIVATE, SELF_PUBLIC -> ViewerRelationship.SELF;
                case FOLLOWER_OF_PRIVATE, FOLLOWER_OF_PUBLIC -> ViewerRelationship.FOLLOWING;
                case REQUESTED_OF_PUBLIC, REQUESTED_OF_PRIVATE -> ViewerRelationship.REQUESTED;
                default -> ViewerRelationship.NONE;
            });
        }
        // The SQL predicates (used to page check-ins and people lists in the database) give the same answers.
        boolean found = sql.sql("SELECT EXISTS (SELECT 1 FROM user_account t WHERE t.id = :target AND "
                + VisibilityPolicy.foundSql("t.id") + ")")
                .param("target", w.target().id()).param("viewer", w.viewer().id()).query(Boolean.class).single();
        boolean visible = sql.sql("SELECT EXISTS (SELECT 1 FROM user_account t WHERE t.id = :target AND "
                + VisibilityPolicy.contentVisibleSql("t.id") + ")")
                .param("target", w.target().id()).param("viewer", w.viewer().id()).query(Boolean.class).single();
        assertThat(found).as("foundSql").isEqualTo(exists);
        assertThat(visible).as("contentVisibleSql").isEqualTo(contentVisible);
    }

    @Test
    void theReverseEdgeIsReadWithTheDecision_BR12_1() {
        TestUser viewer = createSignedInUser();
        TestUser followsViewer = createSignedInUser();
        TestUser requestedViewer = createSignedInUser();
        TestUser nobody = createSignedInUser();
        arrangeFollow(followsViewer, viewer);
        arrangeRequest(requestedViewer, viewer);

        var decisions = policy.ofAll(viewer.id(), List.of(followsViewer.id(), requestedViewer.id(), nobody.id(), viewer.id()));

        assertThat(decisions.get(followsViewer.id()).followsViewer()).isTrue();
        assertThat(decisions.get(followsViewer.id()).hasRequestedViewer()).isFalse();
        assertThat(decisions.get(requestedViewer.id()).hasRequestedViewer()).isTrue();
        assertThat(decisions.get(requestedViewer.id()).followsViewer()).isFalse();
        assertThat(decisions.get(nobody.id()).followsViewer()).isFalse();
        assertThat(decisions.get(viewer.id()).relationship()).isEqualTo(ViewerRelationship.SELF);
        assertThat(decisions.get(viewer.id()).followsViewer()).isFalse();
    }

    @Test
    void anUnverifiedAccountDoesNotExistForAnyone_BR12_10() {
        TestUser viewer = createSignedInUser();
        TestUser unverified = createSignedInUser();
        jdbc.update("UPDATE user_account SET email_verified_at = NULL WHERE id = ?", unverified.id());

        assertThat(policy.of(viewer.id(), unverified.id())).isEmpty();
        assertThat(policy.blockState(viewer.id(), unverified.id())).isEmpty();
        assertThat(user(viewer, unverified).errorCode()).isEqualTo("NOT_FOUND");
    }
}
