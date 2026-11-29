package com.gezgin.feed;

import com.gezgin.checkin.CheckInDirectory;
import com.gezgin.checkin.CheckInDirectory.Target;
import com.gezgin.checkin.CheckInViews.CheckInView;
import com.gezgin.common.error.ForbiddenException;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.RateLimitedException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.common.graphql.TimeIdCursor;
import com.gezgin.common.settings.RuntimeSettings;
import com.gezgin.common.settings.Settings;
import com.gezgin.feed.FeedInputs.AddCommentInput;
import com.gezgin.feed.FeedInputs.DeleteCommentInput;
import com.gezgin.feed.FeedRepository.CommentRow;
import com.gezgin.feed.FeedViews.AddCommentPayloadView;
import com.gezgin.feed.FeedViews.CommentConnectionView;
import com.gezgin.feed.FeedViews.CommentEdgeView;
import com.gezgin.feed.FeedViews.CommentRulesView;
import com.gezgin.feed.FeedViews.CommentView;
import com.gezgin.feed.FeedViews.DeleteCommentPayloadView;
import com.gezgin.profile.ProfileDirectory;
import com.gezgin.profile.ProfileViews.UserView;
import com.gezgin.social.VisibilityPolicy;
import java.time.Clock;
import java.time.Duration;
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
 * Comments (BR-14.3 to BR-14.6, BR-13.4, D-064). Writes run under the locks of {@link CheckInDirectory#lockVisible}: the
 * viewer's account row is locked first, so one user's comments run one after the other and the spam limits are exact, then
 * the check-in row, so the counter always equals the live rows.
 *
 * <p>Decisions: a deleted comment keeps its row ({@code deleted_at}) so that a repeat delete by the author or the owner stays
 * a success and the rate limit keeps counting it; the same text is a duplicate only when the earlier comment is live and
 * younger than 30 seconds; a comment by an author who does not exist for the viewer is neither listed nor deletable by the
 * viewer ({@code NOT_FOUND}).
 */
@Service
class CommentService {

    /** BR-14.4: the same text on the same check-in by the same user within this time is rejected. */
    static final Duration DUPLICATE_WINDOW = Duration.ofSeconds(30);
    /** BR-14.4: {@code comment.maxPerMinute} counts over this sliding window. */
    static final Duration RATE_WINDOW = Duration.ofMinutes(1);

    private final FeedRepository repository;
    private final CheckInDirectory checkIns;
    private final ProfileDirectory profiles;
    private final VisibilityPolicy visibility;
    private final RuntimeSettings settings;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    CommentService(FeedRepository repository, CheckInDirectory checkIns, ProfileDirectory profiles,
            VisibilityPolicy visibility, RuntimeSettings settings, ApplicationEventPublisher events, Clock clock) {
        this.repository = repository;
        this.checkIns = checkIns;
        this.profiles = profiles;
        this.visibility = visibility;
        this.settings = settings;
        this.events = events;
        this.clock = clock;
    }

    CommentRulesView rules() {
        return new CommentRulesView(settings.get(Settings.COMMENT_MAX_LENGTH));
    }

    /** The checks run in the order of the contract: visible check-in, input, duplicate, rate limit (API_CONTRACT section 10). */
    @Transactional
    AddCommentPayloadView add(UUID viewerId, AddCommentInput input) {
        if (input == null) {
            throw new ValidationFailedException("input", "NotNull");
        }
        UUID checkInId = FeedPaging.requireId(input.checkInId(), "checkInId");
        Target target = checkIns.lockVisible(viewerId, checkInId)
                .orElseThrow(() -> new NotFoundException("No such check-in"));

        String body = input.body() == null ? "" : input.body().strip();
        if (body.isEmpty()) {
            throw new ValidationFailedException("body", "NotBlank");
        }
        if (body.codePointCount(0, body.length()) > settings.get(Settings.COMMENT_MAX_LENGTH)) {
            throw new ValidationFailedException("body", "Size");
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        if (repository.duplicateSince(viewerId, checkInId, body, now.minus(DUPLICATE_WINDOW))) {
            throw new ValidationFailedException("body", "Duplicate");
        }
        int perMinute = settings.get(Settings.COMMENT_MAX_PER_MINUTE);
        List<Instant> lastMinute = repository.commentTimesSince(viewerId, now.minus(RATE_WINDOW));
        if (lastMinute.size() >= perMinute) {
            throw new RateLimitedException(retryAfterSeconds(lastMinute, perMinute, now));
        }

        UUID id = UUID.randomUUID();
        repository.insertComment(id, checkInId, viewerId, body, now);
        checkIns.addComments(checkInId, 1);
        if (!target.ownerId().equals(viewerId)) {
            events.publishEvent(new CommentAdded(id, checkInId, target.ownerId(), viewerId, now));
        }
        UserView author = profiles.user(viewerId, viewerId)
                .orElseThrow(() -> new IllegalStateException("the author of a comment cannot see themselves"));
        return new AddCommentPayloadView(new CommentView(id, checkInId, author, body, now, true),
                checkInView(viewerId, checkInId));
    }

    /**
     * BR-14.5: the author of a comment and the owner of its check-in may delete it. A repeat by them is a success. Someone
     * else who can see the check-in and the comment gets {@code FORBIDDEN}; a comment that is unknown, belongs to a deleted
     * or invisible check-in, or whose author does not exist for the viewer is {@code NOT_FOUND}.
     */
    @Transactional
    DeleteCommentPayloadView delete(UUID viewerId, DeleteCommentInput input) {
        UUID id = FeedPaging.requireId(input == null ? null : input.commentId(), "commentId");
        CommentRow first = repository.findComment(id).orElseThrow(() -> new NotFoundException("No such comment"));
        Target target = checkIns.lockVisible(viewerId, first.checkInId())
                .orElseThrow(() -> new NotFoundException("No such comment"));
        // Read again under the check-in lock: every change of a comment holds it.
        CommentRow row = repository.findComment(id).orElseThrow(() -> new NotFoundException("No such comment"));
        boolean author = row.authorId().equals(viewerId);
        boolean owner = target.ownerId().equals(viewerId);
        if (!author && !visibility.ofAll(viewerId, List.of(row.authorId())).containsKey(row.authorId())) {
            throw new NotFoundException("No such comment");
        }
        if (!author && !owner) {
            if (row.deleted()) {
                throw new NotFoundException("No such comment");
            }
            throw new ForbiddenException("Only the author or the owner of the check-in may delete a comment");
        }
        if (!row.deleted() && repository.softDeleteComment(id, clock.instant().truncatedTo(ChronoUnit.MICROS))) {
            checkIns.addComments(row.checkInId(), -1);
        }
        return new DeleteCommentPayloadView(true, checkInView(viewerId, row.checkInId()));
    }

    /** The live comments of a check-in, oldest first; comments of authors who do not exist for the viewer are left out. */
    @Transactional(readOnly = true)
    CommentConnectionView comments(UUID viewerId, String checkInId, Integer first, String after) {
        UUID id = FeedPaging.requireId(checkInId, "checkInId");
        int size = FeedPaging.pageSize(first);
        TimeIdCursor cursor = TimeIdCursor.decode(after);
        Target target = checkIns.findVisible(viewerId, id).orElseThrow(() -> new NotFoundException("No such check-in"));
        List<CommentRow> rows = repository.comments(viewerId, id, cursor, size + 1);
        boolean hasNext = rows.size() > size;
        List<CommentRow> page = hasNext ? rows.subList(0, size) : rows;
        Map<UUID, UserView> authors = profiles.users(viewerId, page.stream().map(CommentRow::authorId).distinct().toList());
        List<CommentEdgeView> edges = new ArrayList<>();
        for (CommentRow row : page) {
            UserView author = authors.get(row.authorId());
            if (author != null) {
                boolean canDelete = row.authorId().equals(viewerId) || target.ownerId().equals(viewerId);
                edges.add(new CommentEdgeView(TimeIdCursor.of(row.createdAt(), row.id()).encode(),
                        new CommentView(row.id(), row.checkInId(), author, row.body(), row.createdAt(), canDelete)));
            }
        }
        String end = edges.isEmpty() ? null : edges.get(edges.size() - 1).cursor();
        return new CommentConnectionView(edges, new PageInfoView(hasNext && end != null, end));
    }

    private CheckInView checkInView(UUID viewerId, UUID checkInId) {
        return checkIns.view(viewerId, checkInId)
                .orElseThrow(() -> new IllegalStateException("check-in cannot be shown to the viewer who locked it"));
    }

    /**
     * Seconds until the limit lets one more comment in: when the (n - max + 1)th oldest comment of the window leaves it.
     * At least 1.
     */
    static long retryAfterSeconds(List<Instant> inWindow, int max, Instant now) {
        int leaving = inWindow.size() - max + 1;
        if (leaving < 1 || leaving > inWindow.size()) {
            return RATE_WINDOW.toSeconds();
        }
        Duration wait = Duration.between(now, inWindow.get(leaving - 1).plus(RATE_WINDOW));
        long seconds = wait.toSeconds() + (wait.toNanosPart() > 0 ? 1 : 0);
        return Math.max(1, seconds);
    }
}
