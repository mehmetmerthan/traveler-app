package com.gezgin.social;

import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.RateLimitedException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.common.graphql.TimeIdCursor;
import com.gezgin.common.ratelimit.RateLimiter;
import com.gezgin.common.settings.RuntimeSettings;
import com.gezgin.common.settings.Settings;
import com.gezgin.media.MediaService;
import com.gezgin.media.PhotoView;
import com.gezgin.profile.ProfileDirectory;
import com.gezgin.profile.ProfileViews.UserView;
import com.gezgin.social.SocialRepository.Entry;
import com.gezgin.social.SocialViews.BlockPayloadView;
import com.gezgin.social.SocialViews.BlockedUserConnectionView;
import com.gezgin.social.SocialViews.BlockedUserEdgeView;
import com.gezgin.social.SocialViews.BlockedUserView;
import com.gezgin.social.SocialViews.FollowPayloadView;
import com.gezgin.social.SocialViews.FollowRequestConnectionView;
import com.gezgin.social.SocialViews.FollowRequestEdgeView;
import com.gezgin.social.SocialViews.FollowRequestView;
import com.gezgin.social.SocialViews.UserConnectionView;
import com.gezgin.social.SocialViews.UserEdgeView;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The operations and lists of the social contract (API_CONTRACT section 10, "Social"): input checks, the call into the
 * {@link SocialGraph} and the payloads. Each operation answers with the other user and the viewer read again inside the
 * same transaction, so the client refreshes the follow button and both counters from the mutation. Every user in an
 * answer goes through the {@link VisibilityPolicy} (through the profile module), and every list is filtered and paged by
 * the policy's own predicates, so a blocked or suspended user is never listed and a page is never short because of them.
 */
@Service
class SocialService {

    static final int DEFAULT_PAGE_SIZE = 20;
    static final int MAX_PAGE_SIZE = 50;
    private static final Duration FOLLOW_WINDOW = Duration.ofHours(1);

    private final SocialGraph graph;
    private final SocialRepository repository;
    private final VisibilityPolicy policy;
    private final ProfileDirectory profiles;
    private final MediaService media;
    private final RateLimiter limiter;
    private final RuntimeSettings settings;

    SocialService(SocialGraph graph, SocialRepository repository, VisibilityPolicy policy, ProfileDirectory profiles,
            MediaService media, RateLimiter limiter, RuntimeSettings settings) {
        this.graph = graph;
        this.repository = repository;
        this.policy = policy;
        this.profiles = profiles;
        this.media = media;
        this.limiter = limiter;
        this.settings = settings;
    }

    // ---- operations -----------------------------------------------------------------------

    /**
     * BR-12.2 rate limit: at most {@code follow.maxPerHour} follows and requests created per user in an hour. The graph
     * decides under its locks whether anything was really created; only then is the hour counted, so a repeat, a
     * self-follow, a blocked or unknown target and every other refused call cost nothing. When the limit is reached the
     * exception rolls the creation (and its events) back. The in-memory limiter is a fixed window (D-022, D-088).
     */
    @Transactional
    FollowPayloadView follow(UUID viewerId, String userId) {
        UUID target = requireId(userId);
        if (graph.follow(viewerId, target)) {
            countFollow(viewerId);
        }
        return payload(viewerId, target);
    }

    private void countFollow(UUID viewerId) {
        int max = settings.get(Settings.FOLLOW_MAX_PER_HOUR);
        if (max == 0) {
            throw new RateLimitedException(FOLLOW_WINDOW.toSeconds());
        }
        limiter.hit("follow:" + viewerId, max, FOLLOW_WINDOW);
    }

    @Transactional
    FollowPayloadView unfollow(UUID viewerId, String userId) {
        UUID target = requireId(userId);
        graph.unfollow(viewerId, target);
        return payload(viewerId, target);
    }

    @Transactional
    FollowPayloadView removeFollower(UUID viewerId, String userId) {
        UUID target = requireId(userId);
        graph.removeFollower(viewerId, target);
        return payload(viewerId, target);
    }

    @Transactional
    FollowPayloadView cancelFollowRequest(UUID viewerId, String userId) {
        UUID target = requireId(userId);
        graph.cancelRequest(viewerId, target);
        return payload(viewerId, target);
    }

    @Transactional
    FollowPayloadView acceptFollowRequest(UUID viewerId, String userId) {
        UUID target = requireId(userId);
        graph.acceptRequest(viewerId, target);
        return payload(viewerId, target);
    }

    @Transactional
    FollowPayloadView rejectFollowRequest(UUID viewerId, String userId) {
        UUID target = requireId(userId);
        graph.rejectRequest(viewerId, target);
        return payload(viewerId, target);
    }

    @Transactional
    BlockPayloadView blockUser(UUID viewerId, String userId) {
        UUID target = requireId(userId);
        graph.block(viewerId, target);
        return new BlockPayloadView(target, true, profiles.own(viewerId));
    }

    @Transactional
    BlockPayloadView unblockUser(UUID viewerId, String userId) {
        UUID target = requireId(userId);
        graph.unblock(viewerId, target);
        return new BlockPayloadView(target, false, profiles.own(viewerId));
    }

    private FollowPayloadView payload(UUID viewerId, UUID targetId) {
        UserView user = profiles.user(viewerId, targetId).orElseThrow(() -> new NotFoundException("No such user"));
        return new FollowPayloadView(user, profiles.own(viewerId));
    }

    // ---- lists ----------------------------------------------------------------------------

    /** The followers of a user; empty when the user's content is hidden from the viewer (BR-12.7). */
    @Transactional(readOnly = true)
    UserConnectionView followers(UUID viewerId, String userId, Integer first, String after) {
        return people(viewerId, userId, true, first, after);
    }

    /** The users a user follows; same rules as {@link #followers}. */
    @Transactional(readOnly = true)
    UserConnectionView following(UUID viewerId, String userId, Integer first, String after) {
        return people(viewerId, userId, false, first, after);
    }

    private UserConnectionView people(UUID viewerId, String userId, boolean followers, Integer first, String after) {
        UUID target = requireId(userId);
        int size = pageSize(first);
        TimeIdCursor cursor = TimeIdCursor.decode(after);
        Visibility decision = policy.of(viewerId, target).orElseThrow(() -> new NotFoundException("No such user"));
        if (decision.contentHidden()) {
            return new UserConnectionView(List.of(), new PageInfoView(false, null));
        }
        Page page = page(repository.followList(viewerId, target, followers, cursor, size + 1), size);
        Map<UUID, UserView> users = profiles.users(viewerId, ids(page.rows()));
        List<UserEdgeView> edges = new ArrayList<>();
        for (Entry row : page.rows()) {
            UserView user = users.get(row.userId());
            if (user != null) {
                edges.add(new UserEdgeView(cursorOf(row), user));
            }
        }
        return new UserConnectionView(edges, pageInfo(page, edges.isEmpty() ? null : edges.get(edges.size() - 1).cursor()));
    }

    /** The pending requests addressed to the viewer, newest first. */
    @Transactional(readOnly = true)
    FollowRequestConnectionView incomingFollowRequests(UUID viewerId, Integer first, String after) {
        int size = pageSize(first);
        TimeIdCursor cursor = TimeIdCursor.decode(after);
        Page page = page(repository.requestList(viewerId, viewerId, cursor, size + 1), size);
        Map<UUID, UserView> users = profiles.users(viewerId, ids(page.rows()));
        List<FollowRequestEdgeView> edges = new ArrayList<>();
        for (Entry row : page.rows()) {
            UserView user = users.get(row.userId());
            if (user != null) {
                edges.add(new FollowRequestEdgeView(cursorOf(row), new FollowRequestView(user, row.at())));
            }
        }
        return new FollowRequestConnectionView(edges,
                pageInfo(page, edges.isEmpty() ? null : edges.get(edges.size() - 1).cursor()));
    }

    /** Counts exactly the requests {@link #incomingFollowRequests} lists. */
    @Transactional(readOnly = true)
    int incomingFollowRequestCount(UUID viewerId) {
        return repository.requestCount(viewerId, viewerId);
    }

    /** The users the viewer blocked, newest block first: basic identity only, never a {@code User}. */
    @Transactional(readOnly = true)
    BlockedUserConnectionView blockedUsers(UUID viewerId, Integer first, String after) {
        int size = pageSize(first);
        TimeIdCursor cursor = TimeIdCursor.decode(after);
        Page page = page(repository.blockList(viewerId, cursor, size + 1), size);
        Map<UUID, SocialRepository.Identity> identities = repository.identities(ids(page.rows())).stream()
                .collect(Collectors.toMap(SocialRepository.Identity::id, Function.identity()));
        List<UUID> mediaIds = identities.values().stream().map(SocialRepository.Identity::avatarMediaId)
                .filter(Objects::nonNull).toList();
        Map<UUID, PhotoView> photos = mediaIds.isEmpty() ? Map.of() : media.photos(mediaIds);
        List<BlockedUserEdgeView> edges = new ArrayList<>();
        for (Entry row : page.rows()) {
            SocialRepository.Identity identity = identities.get(row.userId());
            if (identity != null) {
                PhotoView avatar = identity.avatarMediaId() == null ? null : photos.get(identity.avatarMediaId());
                edges.add(new BlockedUserEdgeView(cursorOf(row), new BlockedUserView(identity.id(), identity.username(),
                        identity.firstName(), identity.lastName(), avatar, row.at())));
            }
        }
        return new BlockedUserConnectionView(edges,
                pageInfo(page, edges.isEmpty() ? null : edges.get(edges.size() - 1).cursor()));
    }

    // ---- helpers --------------------------------------------------------------------------

    /** The rows of one page and whether more follow (the query asked for one row more than the page). */
    private record Page(List<Entry> rows, boolean hasNext) {}

    private static Page page(List<Entry> rows, int size) {
        boolean hasNext = rows.size() > size;
        return new Page(hasNext ? rows.subList(0, size) : rows, hasNext);
    }

    private static PageInfoView pageInfo(Page page, String endCursor) {
        return new PageInfoView(page.hasNext() && endCursor != null, endCursor);
    }

    private static List<UUID> ids(List<Entry> rows) {
        return rows.stream().map(Entry::userId).toList();
    }

    private static String cursorOf(Entry row) {
        return TimeIdCursor.of(row.at(), row.userId()).encode();
    }

    static int pageSize(Integer first) {
        int size = first == null ? DEFAULT_PAGE_SIZE : first;
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationFailedException("first", "Range");
        }
        return size;
    }

    private static UUID requireId(String raw) {
        try {
            return UUID.fromString(raw.strip());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ValidationFailedException("userId", "Format");
        }
    }
}
