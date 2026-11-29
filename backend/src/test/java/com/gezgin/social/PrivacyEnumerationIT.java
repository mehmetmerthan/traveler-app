package com.gezgin.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import graphql.schema.GraphQLFieldDefinition;
import graphql.schema.GraphQLNamedType;
import graphql.schema.GraphQLObjectType;
import graphql.schema.GraphQLSchema;
import graphql.schema.GraphQLType;
import graphql.schema.GraphQLTypeUtil;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.execution.GraphQlSource;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;

/**
 * PRV-5, BR-12.8: every schema field and REST path that can return user content has a recorded privacy decision, and the
 * decision is proved. The test is driven by the schema: it reads the live schema and the live request mappings, so a
 * query, mutation, type, field of {@code User} or REST path added later without a decision fails here, with its name.
 *
 * <p>The decisions are of five kinds. A type is {@code CONTENT} (data about a user that BR-12.7 may hide), {@code BASIC}
 * (identity that is shown whenever the user is) or {@code VALUE} (no user data). A root field is probed when its answer can
 * reach a content type; the probes then try, as a non-follower of a private account, as a user who blocked the owner, as a
 * user the owner blocked and against a suspended owner, to obtain the owner's content (a check-in, its photo, its place
 * visits, its social link, its follower lists), and fail on any trace of it.
 */
class PrivacyEnumerationIT extends SocialTestBase {

    @Autowired
    GraphQlSource graphQlSource;

    @Autowired
    org.springframework.context.ApplicationContext context;

    // ---- the decisions ------------------------------------------------------------------------

    /**
     * ADMIN: a type of the admin API (P6-01). Every object type whose name starts with {@code Admin} is of this kind and is
     * reachable only from root fields named {@code admin...}, which the central role check guards (AdminAuthorizationIT).
     */
    enum TypeKind { CONTENT, BASIC, VALUE, ADMIN }

    private static TypeKind kindOf(String typeName) {
        return typeName.startsWith("Admin") ? TypeKind.ADMIN : TYPES.get(typeName);
    }

    /** The types that carry data about a user, and why the others do not. Every object type must be listed. */
    private static final Map<String, TypeKind> TYPES = new LinkedHashMap<>();

    static {
        // Content (BR-12.7: hidden for a stranger of a private account).
        for (String name : List.of("CheckIn", "VisitedPlace", "VisitedCity", "VisitedCountry", "SocialLink", "Comment",
                "Notification")) {
            TYPES.put(name, TypeKind.CONTENT);
        }
        // A user is shown whenever the user exists for the viewer; its content fields are decided one by one below.
        TYPES.put("User", TypeKind.CONTENT);
        // Phase 5 (P5-01): a user's badges, statistics and ledger are content; leaderboard rows are basic identity.
        for (String name : List.of("UserBadge", "BadgeCollection", "BadgeDetail", "BadgeProgress", "UserStatistics",
                "MostVisitedPlace", "MostVisitedCity", "CategoryCount", "ProvinceProgress", "PointTransaction",
                "PointTransactionEdge", "PointTransactionConnection")) {
            TYPES.put(name, TypeKind.CONTENT);
        }
        for (String name : List.of("LeaderboardEntry", "LeaderboardEdge", "LeaderboardViewer", "LeaderboardConnection")) {
            TYPES.put(name, TypeKind.BASIC);
        }
        TYPES.put("BlockedUser", TypeKind.BASIC);
        TYPES.put("Account", TypeKind.BASIC);
        TYPES.put("Photo", TypeKind.BASIC);
        // ExplorePlace is VALUE on purpose (BR-13.5, D-073): its recentCheckInCount is the popular-places aggregate over all
        // users (the same for every viewer, no identity, no list of who checked in) and distanceMeters depends only on the
        // viewer position the caller sent, so it holds no data about any one user and needs no visibility decision.
        for (String name : List.of("AddCommentPayload", "AppInfo", "AuthPayload", "BadgeCondition", "BadgeSummary", "BlockPayload",
                "BlockedUserConnection", "BlockedUserEdge", "ChallengeConnection", "ChallengeEdge", "ChallengeSummary",
                "CheckInConnection", "CheckInEdge",
                "CheckInResult", "CheckInRules", "City", "CityConnection", "CityEdge", "CityPlaceGroupInfo",
                "CodeRequestPayload", "CommentConnection", "CommentEdge", "CommentRules", "DeleteCheckInPayload",
                "DeleteCommentPayload", "ExplorePlace", "ExplorePlaceConnection", "ExplorePlaceEdge", "ExploreSection",
                "FollowPayload", "FollowRequest", "FollowRequestConnection", "FollowRequestEdge", "LikePayload",
                "MarkAllNotificationsReadPayload", "MarkNotificationReadPayload", "NearbyPlace",
                "NotificationConnection", "NotificationEdge", "NotificationPreference", "NotificationPreferencesPayload",
                "PageInfo", "Place", "PlaceCategory", "PlaceConnection", "PlaceEdge", "PlacePhoto", "PlaceSearchResult",
                "PointLine", "PointsBreakdown", "ProfilePayload", "Province", "ReportPayload", "StaticPage",
                "SuccessPayload", "UpdateCheckInPayload", "UserConnection", "UserEdge", "VisitedRegions")) {
            TYPES.put(name, TypeKind.VALUE);
        }
    }

    enum FieldKind { BASIC, CONTENT }

    /** Every field of {@code User}: basic profile (always shown) or content (hidden by BR-12.7). */
    private static final Map<String, FieldKind> USER_FIELDS_KIND = new LinkedHashMap<>();

    static {
        for (String name : List.of("id", "username", "firstName", "lastName", "bio", "avatar", "cover", "isPrivate",
                "hometown", "followersCount", "followingCount", "uniquePlacesCount", "checkInsCount",
                "earnedBadgesCount", "totalPoints", "viewerRelationship", "isContentHidden", "followsViewer",
                "hasRequestedViewer")) {
            USER_FIELDS_KIND.put(name, FieldKind.BASIC);
        }
        USER_FIELDS_KIND.put("socialLinks", FieldKind.CONTENT);
    }

    enum RootKind {
        /** A query about another user or their content: probed in every scenario. */
        PROBED_QUERY,
        /** A mutation on another user or their content: probed in every scenario. */
        PROBED_MUTATION,
        /** The caller's own lists and account: always about the caller, with other users filtered by the policy. */
        OWN,
        /** No user data in the answer. */
        NO_USER_DATA,
        /** A root field named {@code admin...} (P6-01): role ADMIN, proved by AdminAuthorizationIT; it reaches only admin types. */
        ADMIN,
        /** Mapped, answers NOT_IMPLEMENTED until its task; the task must classify it and add its probe. */
        NOT_IMPLEMENTED
    }

    private static final Map<String, RootKind> ROOTS = new LinkedHashMap<>();

    static {
        for (String name : List.of("ping", "appInfo", "checkInRules", "provinces", "placeCategories", "staticPage",
                "nearbyPlaces", "searchPlaces", "place", "commentRules", "unreadNotificationCount", "searchCities",
                "exploreSections", "exploreSection", "city")) {
            ROOTS.put("Query." + name, RootKind.NO_USER_DATA);
        }
        for (String name : List.of("me", "incomingFollowRequests", "incomingFollowRequestCount", "blockedUsers",
                "notificationPreferences")) {
            ROOTS.put("Query." + name, RootKind.OWN);
        }
        for (String name : List.of("user", "checkIn", "userCheckIns", "placeCheckIns", "visitedPlaces",
                "visitedRegions", "followers", "following", "homeFeed", "checkInLikers", "comments", "notifications",
                "notification", "searchUsers")) {
            ROOTS.put("Query." + name, RootKind.PROBED_QUERY);
        }
        // P5-03: a user's badges are content of that user, probed below.
        for (String name : List.of("badgeCollection", "badge")) {
            ROOTS.put("Query." + name, RootKind.PROBED_QUERY);
        }
        // P5-05: leaderboard rows show other users (basic identity only), probed below.
        ROOTS.put("Query.leaderboard", RootKind.PROBED_QUERY);
        // P5-06: statistics are content of the user (BR-12.7): null when hidden, NOT_FOUND when absent, probed below.
        ROOTS.put("Query.userStatistics", RootKind.PROBED_QUERY);
        // P5-02: the viewer's own ledger; there is no argument that names another user (GamificationContractIT checks it).
        ROOTS.put("Query.pointHistory", RootKind.OWN);
        // P5-04: the viewer's own challenges and progress; no argument names another user (ChallengesIT and GamificationContractIT).
        ROOTS.put("Query.challenges", RootKind.OWN);
        for (String name : List.of("register", "verifyEmail", "resendVerificationCode", "login", "refreshSession",
                "logout", "requestPasswordReset", "resetPassword", "changePassword", "deleteAccount", "updateProfile",
                "setProfilePrivacy", "setHometown", "setSocialLinks", "setLanguage", "createCheckIn",
                "updateNotificationPreference", "sendFeedback")) {
            ROOTS.put("Mutation." + name, RootKind.OWN);
        }
        for (String name : List.of("updateCheckIn", "deleteCheckIn", "follow", "unfollow", "removeFollower",
                "cancelFollowRequest", "acceptFollowRequest", "rejectFollowRequest", "blockUser", "unblockUser",
                "likeCheckIn", "unlikeCheckIn", "addComment", "deleteComment", "markNotificationRead", "reportContent")) {
            ROOTS.put("Mutation." + name, RootKind.PROBED_MUTATION);
        }
        for (String name : List.of("markAllNotificationsRead", "registerPushToken", "unregisterPushToken")) {
            ROOTS.put("Mutation." + name, RootKind.NO_USER_DATA);
        }
    }

    /** The REST paths of the application and what each returns. */
    private static final Map<String, String> REST = Map.of(
            "/api/media", "upload: answers only with the caller's own unattached upload",
            "/api/media/files/{key}", "download: probed below for avatars, covers and check-in photos");

    // ---- schema-driven coverage ---------------------------------------------------------------

    private GraphQLSchema schema() {
        return graphQlSource.schema();
    }

    private static boolean isProbeRoot(GraphQLFieldDefinition field) {
        return Set.of("protectedPing", "whoAmI", "publicProbe", "typedError", "rateLimited", "notImplemented", "explode",
                "tree", "validationFailure", "echoTime", "protectedMutation", "publicMutation").contains(field.getName());
    }

    @Test
    void everyObjectTypeOfTheSchemaHasADecision_PRV5() {
        Set<String> inSchema = new TreeSet<>();
        for (GraphQLNamedType type : schema().getAllTypesAsList()) {
            String name = type.getName();
            if (type instanceof GraphQLObjectType && !name.startsWith("__") && !name.equals("Query")
                    && !name.equals("Mutation") && !name.equals("Subscription") && !name.startsWith("Probe")) {
                inSchema.add(name);
            }
        }
        Set<String> adminTypes = new TreeSet<>(inSchema.stream().filter(name -> kindOf(name) == TypeKind.ADMIN).toList());
        inSchema.removeAll(adminTypes);
        assertThat(adminTypes).as("the admin API has object types, all of kind ADMIN").isNotEmpty();

        assertThat(inSchema).as("object types without a privacy decision are listed in TYPES; stale entries are removed")
                .containsExactlyInAnyOrderElementsOf(TYPES.keySet());
    }

    @Test
    void everyFieldOfUserIsEitherBasicProfileOrContent_PRV5() {
        Set<String> fields = new TreeSet<>();
        schema().getObjectType("User").getFieldDefinitions().forEach(field -> fields.add(field.getName()));

        assertThat(fields).as("a field added to User needs a BR-12.7 decision in USER_FIELDS_KIND")
                .containsExactlyInAnyOrderElementsOf(USER_FIELDS_KIND.keySet());
    }


    /**
     * MINOR-2 of the P6-02 audit: the field set of every other non-admin object type is pinned too, as {@code User} is above.
     * A field added to a type (say a viewer-specific field on {@code Place}) must be classified before this file changes:
     * decide whether it is basic identity, content that BR-12.7 may hide, or a value without user data, and prove it with a
     * probe if it is not a value. The expected sets live in {@code privacy/object-type-fields.txt}.
     */
    @Test
    void everyFieldOfEveryOtherObjectTypeIsPinnedSoANewFieldNeedsADecision_PRV5() throws java.io.IOException {
        Map<String, String> expected = new LinkedHashMap<>();
        try (var in = getClass().getResourceAsStream("/privacy/object-type-fields.txt")) {
            assertThat(in).as("privacy/object-type-fields.txt").isNotNull();
            for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                if (!line.isBlank()) {
                    int colon = line.indexOf(':');
                    expected.put(line.substring(0, colon), line.substring(colon + 1).strip());
                }
            }
        }
        Map<String, String> actual = new LinkedHashMap<>();
        for (GraphQLNamedType type : schema().getAllTypesAsList()) {
            String name = type.getName();
            if (type instanceof GraphQLObjectType object && !name.startsWith("__") && !name.startsWith("Admin")
                    && !name.startsWith("Probe") && !Set.of("Query", "Mutation", "Subscription", "User").contains(name)) {
                actual.put(name, object.getFieldDefinitions().stream().map(GraphQLFieldDefinition::getName).sorted()
                        .collect(java.util.stream.Collectors.joining(", ")));
            }
        }
        assertThat(actual)
                .as("a field added to or removed from an object type needs a privacy classification (BASIC, CONTENT or VALUE) "
                        + "before privacy/object-type-fields.txt is updated")
                .containsExactlyInAnyOrderEntriesOf(expected);
    }
    @Test
    void everyRootFieldHasADecisionAndTheDecisionIsConsistentWithWhatItCanReach_PRV5() {
        Map<String, GraphQLFieldDefinition> roots = new LinkedHashMap<>();
        Map<String, GraphQLFieldDefinition> adminRoots = new LinkedHashMap<>();
        for (String root : List.of("Query", "Mutation")) {
            for (GraphQLFieldDefinition field : schema().getObjectType(root).getFieldDefinitions()) {
                if (isProbeRoot(field)) {
                    continue;
                }
                // P6-01: the name decides, exactly as the central role check does; the kind is RootKind.ADMIN.
                (field.getName().startsWith("admin") ? adminRoots : roots).put(root + "." + field.getName(), field);
            }
        }
        assertThat(adminRoots).as("the admin API has root fields").isNotEmpty();
        for (Map.Entry<String, GraphQLFieldDefinition> admin : adminRoots.entrySet()) {
            assertThat(reachableTypes(admin.getValue())).as("%s (RootKind.ADMIN) reaches only admin types and PageInfo", admin.getKey())
                    .allMatch(name -> kindOf(name) == TypeKind.ADMIN || name.equals("PageInfo"));
        }

        assertThat(roots.keySet()).as("every Query and Mutation field is classified in ROOTS")
                .containsExactlyInAnyOrderElementsOf(ROOTS.keySet());

        for (Map.Entry<String, GraphQLFieldDefinition> root : roots.entrySet()) {
            Set<String> reachable = reachableTypes(root.getValue());
            assertThat(reachable).as("%s is not an admin root and must not reach an admin type", root.getKey())
                    .noneMatch(name -> kindOf(name) == TypeKind.ADMIN);
            boolean reachesUserData = reachable.stream().anyMatch(name -> TYPES.get(name) != TypeKind.VALUE
                    && TYPES.get(name) != null);
            RootKind kind = ROOTS.get(root.getKey());
            if (kind == RootKind.NO_USER_DATA) {
                assertThat(reachesUserData).as("%s is classified as NO_USER_DATA but can reach %s", root.getKey(), reachable)
                        .isFalse();
            }
            if (reachesUserData && kind != RootKind.OWN && kind != RootKind.NOT_IMPLEMENTED) {
                assertThat(kind).as("%s reaches user data and needs a probe", root.getKey())
                        .isIn(RootKind.PROBED_QUERY, RootKind.PROBED_MUTATION);
                assertThat(PROBES).as("a probe for " + root.getKey()).containsKey(root.getKey());
            }
        }
        assertThat(PROBES.keySet()).as("a probe exists exactly for the probed roots")
                .containsExactlyInAnyOrderElementsOf(ROOTS.entrySet().stream()
                        .filter(e -> e.getValue() == RootKind.PROBED_QUERY || e.getValue() == RootKind.PROBED_MUTATION)
                        .map(Map.Entry::getKey).toList());
    }

    private Set<String> reachableTypes(GraphQLFieldDefinition root) {
        Set<String> seen = new HashSet<>();
        Deque<GraphQLType> queue = new ArrayDeque<>();
        queue.add(GraphQLTypeUtil.unwrapAll(root.getType()));
        while (!queue.isEmpty()) {
            GraphQLType type = queue.poll();
            if (type instanceof GraphQLObjectType object && seen.add(object.getName())) {
                object.getFieldDefinitions().forEach(field -> queue.add(GraphQLTypeUtil.unwrapAll(field.getType())));
            }
        }
        return seen;
    }

    @Test
    void everyRestPathOfTheApplicationHasADecision_PRV5() {
        Set<String> paths = new TreeSet<>();
        for (var mapping : context.getBeansOfType(
                org.springframework.web.servlet.mvc.method.RequestMappingInfoHandlerMapping.class).values()) {
            for (Object key : mapping.getHandlerMethods().keySet()) {
                if (key instanceof RequestMappingInfo info && info.getPathPatternsCondition() != null) {
                    paths.addAll(info.getPathPatternsCondition().getPatternValues());
                }
            }
        }
        paths.removeIf(path -> path.equals("/error") || path.startsWith("/actuator") || path.startsWith("/graphql")
                || path.startsWith("/graphiql"));

        assertThat(paths).as("every REST path is classified in REST (static pages and media are the known ones)")
                .isSubsetOf(Stream.concat(REST.keySet().stream(), Stream.of("/legal/{slug}", "/{slug}")).toList());
        assertThat(paths).contains("/api/media", "/api/media/files/{key}");
        // The development clock control and job trigger (/dev/clock, /dev/jobs/run) exist only in the dev profile and return no
        // user content; this application (profile test) has none of them, which DevClockAbsentIT proves from the other side.
        assertThat(paths).as("no development path outside the dev profile").noneMatch(path -> path.startsWith("/dev"));
    }

    // ---- the probes ---------------------------------------------------------------------------

    enum Scenario {
        /** A private account, the viewer has no relationship (or only a pending request). */
        STRANGER_OF_PRIVATE,
        /** The viewer blocked the owner. */
        VIEWER_BLOCKED_OWNER,
        /** The owner blocked the viewer. */
        OWNER_BLOCKED_VIEWER,
        /** The owner is suspended. */
        OWNER_SUSPENDED;

        boolean ownerAbsent() {
            return this != STRANGER_OF_PRIVATE;
        }
    }

    private record World(TestUser viewer, TestUser owner, UUID place, Posted post, String caption, String linkUrl,
            TestUser friend, String avatarUrl, UUID commentId, String commentBody, UUID notificationId, UUID badgeId) {

        /** Everything that identifies the owner's content; none of it may appear in an answer to the viewer. */
        List<String> markers() {
            return List.of(post.checkInId().toString(), caption, post.photoUrl(), place.toString(), linkUrl,
                    friend.id().toString(), commentId.toString(), commentBody, EARNED_STAMP);
        }
    }

    /** The moment the owner earned a badge in every world: it appears in no answer to a viewer who may not see it. */
    static final String EARNED_STAMP = "2025-02-03T04:05:06";

    private World world(Scenario scenario) {
        TestUser owner = createSignedInUser();
        TestUser viewer = createSignedInUser();
        TestUser friend = createSignedInUser();
        UUID place = place();
        String avatar = setAvatar(owner);
        Posted post = checkInWithPhoto(owner, place);
        String caption = "secret caption " + UUID.randomUUID();
        jdbc.update("UPDATE checkin SET caption = ? WHERE id = ?", caption, post.checkInId());
        String link = "https://owner-" + UUID.randomUUID().toString().substring(0, 8) + ".example.com";
        jdbc.update("INSERT INTO social_link (id, user_id, platform, url) VALUES (?, ?, 'WEBSITE', ?)",
                UUID.randomUUID(), owner.id(), link);
        arrangeFollow(friend, owner);
        arrangeFollow(owner, friend);
        // A like of the friend and a comment of the owner on the check-in: the viewer must not learn of either.
        UUID commentId = UUID.randomUUID();
        String commentBody = "secret comment " + UUID.randomUUID();
        jdbc.update("INSERT INTO checkin_like (user_id, checkin_id, created_at) VALUES (?, ?, now())", friend.id(),
                post.checkInId());
        jdbc.update("INSERT INTO comment (id, checkin_id, author_id, body, created_at) VALUES (?, ?, ?, ?, now())",
                commentId, post.checkInId(), owner.id(), commentBody);
        jdbc.update("UPDATE checkin SET like_count = 1, comment_count = 1 WHERE id = ?", post.checkInId());
        switch (scenario) {
            case STRANGER_OF_PRIVATE -> makePrivate(owner);
            case VIEWER_BLOCKED_OWNER -> arrangeBlock(viewer, owner);
            case OWNER_BLOCKED_VIEWER -> arrangeBlock(owner, viewer);
            case OWNER_SUSPENDED -> suspend(owner);
        }
        UUID badgeId = jdbc.queryForObject("SELECT id FROM badge WHERE code = 'CITY_ISTANBUL'", UUID.class);
        jdbc.update("INSERT INTO earned_badge (id, user_id, badge_id, earned_at) VALUES (?, ?, ?, '2025-02-03T04:05:06.789Z')"
                + " ON CONFLICT ON CONSTRAINT uq_earned_badge DO UPDATE SET earned_at = EXCLUDED.earned_at",
                UUID.randomUUID(), owner.id(), badgeId);
        // P5-05: the owner is ranked this month and overall and holds a monthly winner badge, so a leaderboard has something to leak.
        jdbc.update("UPDATE user_stats SET total_points = 500, points_last_changed_at = ? WHERE user_id = ?",
                java.sql.Timestamp.from(clock.instant()), owner.id());
        jdbc.update("INSERT INTO user_monthly_points (user_id, month, points, last_changed_at) VALUES (?, ?, 500, ?)"
                + " ON CONFLICT (user_id, month) DO UPDATE SET points = 500, last_changed_at = EXCLUDED.last_changed_at", owner.id(),
                "2026-01", java.sql.Timestamp.from(clock.instant()));
        jdbc.update("INSERT INTO earned_badge (id, user_id, badge_id, month, earned_at) SELECT ?, ?, id, '2025-12',"
                + " '2025-02-03T04:05:06.789Z' FROM badge WHERE code = 'MONTHLY_CHAMPION'", UUID.randomUUID(), owner.id());
        UUID notificationId = UUID.randomUUID();
        jdbc.update("INSERT INTO notification (id, recipient_id, type, actor_id, created_at) VALUES (?, ?, 'NEW_FOLLOWER', ?, now())",
                notificationId, viewer.id(), owner.id());
        return new World(viewer, owner, place, post, caption, link, friend, avatar, commentId, commentBody, notificationId, badgeId);
    }

    /** One attack: the document the viewer sends, and what an answer may contain. */
    private record Probe(Function<World, String> document, boolean answersNotFoundWhenOwnerAbsent) {}

    private static final String USER_ALL = "id username isPrivate followersCount isContentHidden viewerRelationship"
            + " socialLinks { platform url } avatar { url } cover { url }";
    private static final String CHECK_IN_ALL = "id caption createdAt photos { id url thumbnailUrl } author { id username }"
            + " place { id name }";
    private static final String CONNECTION_USERS = "{ edges { node { id username socialLinks { url } } } pageInfo { hasNextPage } }";

    private static final Map<String, Probe> PROBES = new LinkedHashMap<>();

    static {
        PROBES.put("Query.user", new Probe(w -> "{ user(id: \"%s\") { %s } }".formatted(w.owner().id(), USER_ALL), true));
        PROBES.put("Query.checkIn", new Probe(w -> "{ checkIn(id: \"%s\") { %s } }".formatted(w.post().checkInId(),
                CHECK_IN_ALL), true));
        PROBES.put("Query.userCheckIns", new Probe(w -> "{ userCheckIns(userId: \"%s\") { edges { node { %s } } } }"
                .formatted(w.owner().id(), CHECK_IN_ALL), true));
        PROBES.put("Query.placeCheckIns", new Probe(w -> "{ placeCheckIns(placeId: \"%s\") { edges { node { %s } } } }"
                .formatted(w.place(), CHECK_IN_ALL), false));
        PROBES.put("Query.visitedPlaces", new Probe(w -> ("{ visitedPlaces(userId: \"%s\") { placeId name latitude longitude"
                + " visitCount } }").formatted(w.owner().id()), true));
        PROBES.put("Query.visitedRegions", new Probe(w -> ("{ visitedRegions(userId: \"%s\") { cities { key name }"
                + " countries { countryCode name } } }").formatted(w.owner().id()), true));
        PROBES.put("Query.followers", new Probe(w -> "{ followers(userId: \"%s\") %s }".formatted(w.owner().id(),
                CONNECTION_USERS), true));
        PROBES.put("Query.following", new Probe(w -> "{ following(userId: \"%s\") %s }".formatted(w.owner().id(),
                CONNECTION_USERS), true));
        for (String operation : List.of("follow", "unfollow", "removeFollower", "cancelFollowRequest",
                "acceptFollowRequest", "rejectFollowRequest")) {
            PROBES.put("Mutation." + operation, new Probe(w -> ("mutation { %s(input: { userId: \"%s\" }) { user { %s } viewer"
                    + " { id } } }").formatted(operation, w.owner().id(), USER_ALL), true));
        }
        PROBES.put("Mutation.blockUser", new Probe(w -> ("mutation { blockUser(input: { userId: \"%s\" }) { userId isBlocked"
                + " viewer { id } } }").formatted(w.owner().id()), true));
        PROBES.put("Mutation.unblockUser", new Probe(w -> ("mutation { unblockUser(input: { userId: \"%s\" }) { userId"
                + " isBlocked viewer { id } } }").formatted(w.owner().id()), true));
        PROBES.put("Query.homeFeed", new Probe(w -> "{ homeFeed { edges { node { %s } } } }".formatted(CHECK_IN_ALL), false));
        PROBES.put("Query.checkInLikers", new Probe(w -> "{ checkInLikers(checkInId: \"%s\") %s }"
                .formatted(w.post().checkInId(), CONNECTION_USERS), true));
        PROBES.put("Query.comments", new Probe(w -> ("{ comments(checkInId: \"%s\") { edges { node { id body createdAt"
                + " viewerCanDelete author { id username } } } } }").formatted(w.post().checkInId()), true));
        PROBES.put("Mutation.likeCheckIn", new Probe(w -> ("mutation { likeCheckIn(input: { checkInId: \"%s\" })"
                + " { checkIn { %s likeCount commentCount viewerHasLiked } } }").formatted(w.post().checkInId(),
                CHECK_IN_ALL), true));
        PROBES.put("Mutation.unlikeCheckIn", new Probe(w -> ("mutation { unlikeCheckIn(input: { checkInId: \"%s\" })"
                + " { checkIn { %s likeCount } } }").formatted(w.post().checkInId(), CHECK_IN_ALL), true));
        PROBES.put("Mutation.addComment", new Probe(w -> ("mutation { addComment(input: { checkInId: \"%s\","
                + " body: \"hijack\" }) { comment { id body } checkIn { %s } } }").formatted(w.post().checkInId(),
                CHECK_IN_ALL), true));
        PROBES.put("Mutation.deleteComment", new Probe(w -> ("mutation { deleteComment(input: { commentId: \"%s\" })"
                + " { success checkIn { %s } } }").formatted(w.commentId(), CHECK_IN_ALL), true));
        PROBES.put("Query.notifications", new Probe(w -> "{ notifications { edges { node { id type actor { %s } checkIn { id } } } } }"
                .formatted(USER_ALL), false));
        PROBES.put("Query.notification", new Probe(w -> "{ notification(id: \"%s\") { id type actor { %s } } }"
                .formatted(w.notificationId(), USER_ALL), true));
        PROBES.put("Mutation.markNotificationRead", new Probe(w -> ("mutation { markNotificationRead(input: {"
                + " notificationId: \"%s\" }) { unreadCount notification { id actor { %s } } } }")
                .formatted(w.notificationId(), USER_ALL), true));
        PROBES.put("Mutation.updateCheckIn", new Probe(w -> ("mutation { updateCheckIn(input: { checkInId: \"%s\","
                + " caption: \"hijack\" }) { checkIn { %s } } }").formatted(w.post().checkInId(), CHECK_IN_ALL), true));
        // Search lists the owner by name: a private owner with basic identity only, a blocked, blocking or suspended one not at all.
        PROBES.put("Query.searchUsers", new Probe(w -> "{ searchUsers(text: \"%s\") { edges { node { %s } } } }"
                .formatted(w.owner().id().toString().replace("-", "").substring(0, 12), USER_ALL), false));
        PROBES.put("Mutation.reportContent", new Probe(w -> ("mutation { reportContent(input: { targetType: CHECKIN,"
                + " targetId: \"%s\", reason: SPAM }) { reportId status alreadyReported } }").formatted(w.post().checkInId()), true));
        PROBES.put("Query.badgeCollection", new Probe(w -> ("{ badgeCollection(userId: \"%s\") { badges { badge { code } isEarned earnedAt"
                + " progress { current target } } earnedCount totalCount isContentHidden monthlyBadges { month earnedAt }"
                + " hometown { code } } }").formatted(w.owner().id()), true));
        PROBES.put("Query.userStatistics", new Probe(w -> ("{ userStatistics(userId: \"%s\") { totalCheckIns uniquePlaces citiesVisited"
                + " countriesVisited totalPoints monthlyPoints month badgesEarned challengesCompleted mostVisitedPlace { place { id name } visitCount }"
                + " mostVisitedCity { key name provinceCode countryCode visitCount } longestStreakDays"
                + " categoryDistribution { category { code } placesCount } provinces { visited total visitedCodes } } }").formatted(w.owner().id()), true));
        PROBES.put("Query.badge", new Probe(w -> ("{ badge(id: \"%s\", userId: \"%s\") { badge { code } isEarned earnedAt"
                + " progress { current target } isContentHidden } }").formatted(w.badgeId(), w.owner().id()), true));
        // P5-05: the owner has points this month and in total and a monthly winner badge (see world()). A hidden or absent owner is not a row,
        // and a private owner is a row with basic identity and no badge. Both periods and both audiences are asked.
        String leaderboardView = "{ edges { node { rank points user { id username isContentHidden socialLinks { url } avatar { url } }"
                + " specialBadge { isEarned month badge { code } } } } viewer { isRanked rank points } }";
        PROBES.put("Query.leaderboard", new Probe(w -> "{ gm: leaderboard(audience: GLOBAL, period: THIS_MONTH) " + leaderboardView
                + " ga: leaderboard(audience: GLOBAL, period: ALL_TIME) " + leaderboardView
                + " fm: leaderboard(audience: FRIENDS, period: THIS_MONTH) " + leaderboardView
                + " fa: leaderboard(audience: FRIENDS, period: ALL_TIME) " + leaderboardView + " }", false));
        PROBES.put("Mutation.deleteCheckIn", new Probe(w -> ("mutation { deleteCheckIn(input: { checkInId: \"%s\" })"
                + " { success } }").formatted(w.post().checkInId()), true));
    }

    static Stream<Arguments> probeCases() {
        return PROBES.keySet().stream().flatMap(root -> Stream.of(Scenario.values())
                .map(scenario -> Arguments.of(root, scenario)));
    }

    @ParameterizedTest(name = "{0} as {1}")
    @MethodSource("probeCases")
    void noRootFieldYieldsTheOwnersContentToAStrangerOrABlockedUser_PRV5(String root, Scenario scenario) {
        World w = world(scenario);
        Probe probe = PROBES.get(root);
        if (root.equals("Query.homeFeed") && scenario != Scenario.STRANGER_OF_PRIVATE) {
            // The viewer follows the owner (a stale edge: the feed must still hide the owner through the policy).
            arrangeFollow(w.viewer(), w.owner());
        }

        GraphQlResponse response = graphql(probe.document().apply(w), token(w.viewer()));

        // No trace of the owner's content, whatever the answer is.
        for (String marker : w.markers()) {
            assertThat(response.body()).as("%s as %s must not contain %s", root, scenario, marker).doesNotContain(marker);
        }
        assertThat(response.body()).doesNotContain("hijack");
        // A hidden or absent owner never shows an earned badge (BR-12.7: badges and badge progress are content).
        assertThat(response.body()).doesNotContain("\"isEarned\":true");
        // No report was filed by the attempt (the check-in is not visible to the viewer in any scenario).
        assertThat(count("SELECT count(*) FROM report")).isZero();
        // No like of the viewer, no new comment, the arranged comment untouched, the counters as arranged.
        assertThat(count("SELECT count(*) FROM checkin_like WHERE user_id = ?", w.viewer().id())).isZero();
        assertThat(count("SELECT count(*) FROM comment WHERE body = ?", "hijack")).isZero();
        assertThat(count("SELECT count(*) FROM comment WHERE id = ? AND deleted_at IS NULL", w.commentId())).isEqualTo(1);
        assertThat(count("SELECT like_count * 10 + comment_count FROM checkin WHERE id = ?", w.post().checkInId()))
                .isEqualTo(11);
        // The owner's content is untouched by the attempt.
        assertThat(count("SELECT count(*) FROM checkin WHERE id = ? AND deleted_at IS NULL AND caption = ?",
                w.post().checkInId(), w.caption())).isEqualTo(1);
        if (scenario.ownerAbsent() && probe.answersNotFoundWhenOwnerAbsent()) {
            boolean idempotentBlock = root.equals("Mutation.blockUser") && scenario == Scenario.VIEWER_BLOCKED_OWNER;
            boolean ownBlockUndone = root.equals("Mutation.unblockUser") && scenario == Scenario.VIEWER_BLOCKED_OWNER;
            if (idempotentBlock || ownBlockUndone) {
                // The viewer's own block, repeated or removed: a success. A block by the other side is NOT_FOUND, even for unblock.
                assertThat(response.value("$.errors")).as(response.body()).isNull();
            } else {
                assertThat(response.errorCodeOrNull()).as(root + " as " + scenario + ": " + response.body())
                        .isEqualTo("NOT_FOUND");
            }
        }
        if (root.equals("Query.leaderboard")) {
            String ownerId = w.owner().id().toString();
            String ownerName = jdbc.queryForObject("SELECT username FROM user_account WHERE id = ?", String.class, w.owner().id());
            if (scenario.ownerAbsent()) {
                // Blocked either way or suspended: not a row of any of the four views, and nothing of them in the answer.
                assertThat(response.body()).as("%s as %s", root, scenario).doesNotContain(ownerId).doesNotContain(ownerName);
            } else {
                // A private stranger is a row with basic identity: listed, content hidden, no special badge, no social links.
                assertThat(response.value("$.errors")).as(response.body()).isNull();
                assertThat(response.body()).contains(ownerId).contains("\"isContentHidden\":true").doesNotContain("MONTHLY_CHAMPION");
                assertThat((Integer) response.path("$.data.gm.edges[0].node.rank")).isEqualTo(1);
                assertThat((Integer) response.path("$.data.ga.edges[0].node.points")).isEqualTo(500);
                assertThat((List<?>) response.path("$.data.fm.edges")).as("the owner is not a friend").isEmpty();
            }
        }
        if (scenario == Scenario.STRANGER_OF_PRIVATE) {
            // The profile still answers (basic profile) and says the content is hidden.
            if (root.equals("Query.user")) {
                assertThat((Boolean) response.path("$.data.user.isContentHidden")).isTrue();
                assertThat((List<?>) response.path("$.data.user.socialLinks")).isEmpty();
            }
            if (root.equals("Query.userCheckIns") || root.equals("Query.placeCheckIns")) {
                assertThat((List<?>) response.path("$.data.%s.edges".formatted(root.substring("Query.".length()))))
                        .isEmpty();
            }
            if (root.equals("Query.badgeCollection")) {
                assertThat((Boolean) response.path("$.data.badgeCollection.isContentHidden")).isTrue();
                assertThat((List<?>) response.path("$.data.badgeCollection.badges")).isEmpty();
                assertThat((List<?>) response.path("$.data.badgeCollection.monthlyBadges")).isEmpty();
            }
            if (root.equals("Query.badge")) {
                assertThat((Boolean) response.path("$.data.badge.isContentHidden")).isTrue();
                assertThat((Boolean) response.path("$.data.badge.isEarned")).isFalse();
                assertThat((Object) response.path("$.data.badge.progress")).isNull();
            }
            if (root.equals("Query.userStatistics")) {
                assertThat(response.value("$.errors")).as(response.body()).isNull();
                assertThat((Object) response.path("$.data.userStatistics")).isNull();
            }
            if (root.equals("Query.visitedPlaces")) {
                assertThat((List<?>) response.path("$.data.visitedPlaces")).isEmpty();
            }
        }
    }

    @Test
    void theOwnListsOfTheCallerNeverShowTheContentOfAUserTheCallerMayNotSee_PRV5() {
        TestUser viewer = createSignedInUser();
        TestUser privateRequester = createSignedInUser();
        UUID place = place();
        Posted post = checkInWithPhoto(privateRequester, place);
        String link = "https://requester.example.com";
        jdbc.update("INSERT INTO social_link (id, user_id, platform, url) VALUES (?, ?, 'WEBSITE', ?)",
                UUID.randomUUID(), privateRequester.id(), link);
        makePrivate(privateRequester);
        arrangeRequest(privateRequester, viewer);

        GraphQlResponse response = graphql("""
                { incomingFollowRequests { edges { node { createdAt user { id isContentHidden socialLinks { url } } } } } }""",
                token(viewer));

        assertThat(response.value("$.errors")).as(response.body()).isNull();
        assertThat((String) response.path("$.data.incomingFollowRequests.edges[0].node.user.id"))
                .isEqualTo(privateRequester.id().toString());
        assertThat((Boolean) response.path("$.data.incomingFollowRequests.edges[0].node.user.isContentHidden")).isTrue();
        assertThat(response.body()).doesNotContain(link).doesNotContain(post.checkInId().toString());
        // The same user through a follow payload: still only the basic profile.
        GraphQlResponse viaFollow = follow(viewer, privateRequester);
        assertThat(viaFollow.value("$.errors")).as(viaFollow.body()).isNull();
        assertThat(viaFollow.body()).doesNotContain(link);
    }

    // ---- the REST path -------------------------------------------------------------------------

    @ParameterizedTest(name = "media download as {0}")
    @MethodSource("scenarios")
    void mediaDownloadsFollowTheSamePolicy_PRV5(Scenario scenario) {
        World w = world(scenario);
        String token = token(w.viewer());

        int photo = download(token, w.post().photoUrl()).status();
        int avatar = download(token, w.avatarUrl()).status();

        assertThat(photo).as("check-in photo as %s", scenario).isEqualTo(404);
        // The avatar is basic profile: a stranger of a private account may fetch it, an absent user's is not served,
        // and the one who blocked the owner may (the blocked list shows it).
        int expectedAvatar = switch (scenario) {
            case STRANGER_OF_PRIVATE, VIEWER_BLOCKED_OWNER -> 200;
            case OWNER_BLOCKED_VIEWER, OWNER_SUSPENDED -> 404;
        };
        assertThat(avatar).as("avatar as %s", scenario).isEqualTo(expectedAvatar);
        assertThat(download(null, w.post().photoUrl()).status()).as("no token").isEqualTo(401);
    }

    static Stream<Arguments> scenarios() {
        return Stream.of(Scenario.values()).map(Arguments::of);
    }

    // ---- stubs ------------------------------------------------------------------------------------

    @Test
    void everyOperationStillMarkedNotImplementedReallyAnswersNotImplemented_PRV5() {
        // When a task implements one of them it must move it to a probed or own kind with its probe; until then it must
        // not quietly return content. SocialContractIT holds the documents; here one minimal document per operation.
        TestUser viewer = createSignedInUser();
        // The Phase 5 contract stubs (P5-01; every one is implemented since P5-06, so none is left); a task that adds a stub adds its document here and classifies its root.
        Map<String, String> documents = new LinkedHashMap<>();

        assertThat(documents.keySet()).as("a document for every NOT_IMPLEMENTED root")
                .containsExactlyInAnyOrderElementsOf(ROOTS.entrySet().stream()
                        .filter(e -> e.getValue() == RootKind.NOT_IMPLEMENTED).map(Map.Entry::getKey).toList());
        List<String> implemented = new ArrayList<>();
        documents.forEach((root, document) -> {
            GraphQlResponse response = graphql(document, token(viewer));
            if (!"NOT_IMPLEMENTED".equals(response.errorCodeOrNull())) {
                implemented.add(root + " -> " + response.body());
            }
        });
        assertThat(implemented).as("operations that answer something other than NOT_IMPLEMENTED need a decision").isEmpty();
    }
}
