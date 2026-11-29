package com.gezgin.feed;

import com.gezgin.checkin.CheckInDirectory;
import com.gezgin.checkin.CheckInDirectory.Target;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.common.graphql.TimeIdCursor;
import com.gezgin.feed.FeedInputs.LikeCheckInInput;
import com.gezgin.feed.FeedInputs.UnlikeCheckInInput;
import com.gezgin.feed.FeedRepository.LikeRow;
import com.gezgin.feed.FeedViews.LikePayloadView;
import com.gezgin.profile.ProfileDirectory;
import com.gezgin.profile.ProfileViews.UserView;
import com.gezgin.social.SocialViews.UserConnectionView;
import com.gezgin.social.SocialViews.UserEdgeView;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Likes (BR-14.1, BR-14.2, BR-13.4). A like and an unlike are idempotent: the primary key of {@code checkin_like} decides
 * whether a row changed, the counter on the check-in changes in the same transaction only then, and the event is published
 * only then. Everything runs under the locks of {@link CheckInDirectory#lockVisible}, which also decide that the check-in is
 * visible to the viewer, not deleted and not hidden by a block (otherwise {@code NOT_FOUND}).
 */
@Service
class LikeService {

    private final FeedRepository repository;
    private final CheckInDirectory checkIns;
    private final ProfileDirectory profiles;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    LikeService(FeedRepository repository, CheckInDirectory checkIns, ProfileDirectory profiles,
            ApplicationEventPublisher events, Clock clock) {
        this.repository = repository;
        this.checkIns = checkIns;
        this.profiles = profiles;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    LikePayloadView like(UUID viewerId, LikeCheckInInput input) {
        UUID id = FeedPaging.requireId(input == null ? null : input.checkInId(), "checkInId");
        Target target = checkIns.lockVisible(viewerId, id).orElseThrow(() -> new NotFoundException("No such check-in"));
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        if (repository.insertLike(viewerId, id, now)) {
            checkIns.addLikes(id, 1);
            if (!target.ownerId().equals(viewerId)) {
                events.publishEvent(new CheckInLiked(id, target.ownerId(), viewerId, now));
            }
        }
        return payload(viewerId, id);
    }

    @Transactional
    LikePayloadView unlike(UUID viewerId, UnlikeCheckInInput input) {
        UUID id = FeedPaging.requireId(input == null ? null : input.checkInId(), "checkInId");
        Target target = checkIns.lockVisible(viewerId, id).orElseThrow(() -> new NotFoundException("No such check-in"));
        if (repository.deleteLike(viewerId, id)) {
            checkIns.addLikes(id, -1);
            if (!target.ownerId().equals(viewerId)) {
                events.publishEvent(new CheckInUnliked(id, target.ownerId(), viewerId,
                        clock.instant().truncatedTo(ChronoUnit.MICROS)));
            }
        }
        return payload(viewerId, id);
    }

    private LikePayloadView payload(UUID viewerId, UUID checkInId) {
        return new LikePayloadView(checkIns.view(viewerId, checkInId)
                .orElseThrow(() -> new IllegalStateException("check-in cannot be shown to the viewer who locked it")));
    }

    /**
     * The users who liked a check-in, most recent like first. A liker who does not exist for the viewer (blocked either
     * way, suspended) is left out by the policy's SQL predicate, so the page is exact; {@code likeCount} may be larger than
     * the list (D-064).
     */
    @Transactional(readOnly = true)
    UserConnectionView likers(UUID viewerId, String checkInId, Integer first, String after) {
        UUID id = FeedPaging.requireId(checkInId, "checkInId");
        int size = FeedPaging.pageSize(first);
        TimeIdCursor cursor = TimeIdCursor.decode(after);
        checkIns.findVisible(viewerId, id).orElseThrow(() -> new NotFoundException("No such check-in"));
        List<LikeRow> rows = repository.likers(viewerId, id, cursor, size + 1);
        boolean hasNext = rows.size() > size;
        List<LikeRow> page = hasNext ? rows.subList(0, size) : rows;
        Map<UUID, UserView> users = profiles.users(viewerId, page.stream().map(LikeRow::userId).toList());
        List<UserEdgeView> edges = new ArrayList<>();
        for (LikeRow row : page) {
            UserView user = users.get(row.userId());
            if (user != null) {
                edges.add(new UserEdgeView(TimeIdCursor.of(row.createdAt(), row.userId()).encode(), user));
            }
        }
        String end = edges.isEmpty() ? null : edges.get(edges.size() - 1).cursor();
        return new UserConnectionView(edges, new PageInfoView(hasNext && end != null, end));
    }
}
