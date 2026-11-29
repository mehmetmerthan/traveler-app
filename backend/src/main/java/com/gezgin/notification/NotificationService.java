package com.gezgin.notification;

import com.gezgin.checkin.CheckInDirectory;
import com.gezgin.checkin.CheckInViews.CheckInView;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.common.graphql.TimeIdCursor;
import com.gezgin.feed.FeedDirectory;
import com.gezgin.feed.FeedViews.CommentView;
import com.gezgin.notification.NotificationRepository.NotificationRow;
import com.gezgin.notification.NotificationViews.MarkAllNotificationsReadPayloadView;
import com.gezgin.notification.NotificationViews.MarkNotificationReadPayloadView;
import com.gezgin.notification.NotificationViews.NotificationConnectionView;
import com.gezgin.notification.NotificationViews.NotificationEdgeView;
import com.gezgin.notification.NotificationViews.NotificationView;
import com.gezgin.profile.ProfileDirectory;
import com.gezgin.profile.ProfileViews.UserView;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reading and marking the viewer's notifications (BR-15.3, BR-15.4, BR-15.7, D-064). The shown set is decided in SQL by one
 * predicate (the actor exists for the viewer, the check-in and the comment are not deleted), so the list, the single read,
 * the unread count and mark-as-read agree. The embedded users, check-ins and comments are then built through the same
 * policy-checked directories as everywhere else; a node whose embedded object cannot be shown is dropped (when in doubt,
 * hide).
 */
@Service
class NotificationService {

    static final int DEFAULT_PAGE_SIZE = 20;
    static final int MAX_PAGE_SIZE = 50;

    private final NotificationRepository repository;
    private final ProfileDirectory profiles;
    private final CheckInDirectory checkIns;
    private final FeedDirectory feed;
    private final Clock clock;

    NotificationService(NotificationRepository repository, ProfileDirectory profiles, CheckInDirectory checkIns,
            FeedDirectory feed, Clock clock) {
        this.repository = repository;
        this.profiles = profiles;
        this.checkIns = checkIns;
        this.feed = feed;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    NotificationConnectionView list(UUID viewerId, Integer first, String after) {
        int size = first == null ? DEFAULT_PAGE_SIZE : first;
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationFailedException("first", "Range");
        }
        TimeIdCursor cursor = TimeIdCursor.decode(after);
        List<NotificationRow> rows = repository.list(viewerId, cursor, size + 1);
        boolean hasNext = rows.size() > size;
        List<NotificationRow> page = hasNext ? rows.subList(0, size) : rows;
        Map<UUID, NotificationView> views = views(viewerId, page);
        List<NotificationEdgeView> edges = new ArrayList<>();
        for (NotificationRow row : page) {
            NotificationView view = views.get(row.id());
            if (view != null) {
                edges.add(new NotificationEdgeView(TimeIdCursor.of(row.createdAt(), row.id()).encode(), view));
            }
        }
        // The cursor continues after the last row read, also when the last rows of the page were dropped.
        NotificationRow last = page.isEmpty() ? null : page.get(page.size() - 1);
        String end = last == null ? null : TimeIdCursor.of(last.createdAt(), last.id()).encode();
        return new NotificationConnectionView(edges, new PageInfoView(hasNext && end != null, end));
    }

    @Transactional(readOnly = true)
    NotificationView get(UUID viewerId, String id) {
        UUID notificationId = requireId(id, "id");
        return viewOf(viewerId, repository.findVisible(viewerId, notificationId));
    }

    @Transactional(readOnly = true)
    int unreadCount(UUID viewerId) {
        return repository.countUnread(viewerId);
    }

    @Transactional
    MarkNotificationReadPayloadView markRead(UUID viewerId, String id) {
        UUID notificationId = requireId(id, "notificationId");
        Optional<NotificationRow> found = repository.findVisible(viewerId, notificationId);
        if (found.isEmpty()) {
            throw new NotFoundException("No such notification");
        }
        repository.markRead(notificationId, clock.instant().truncatedTo(ChronoUnit.MICROS));
        NotificationView view = viewOf(viewerId, repository.findVisible(viewerId, notificationId));
        return new MarkNotificationReadPayloadView(view, repository.countUnread(viewerId));
    }

    @Transactional
    MarkAllNotificationsReadPayloadView markAllRead(UUID viewerId) {
        repository.markAllRead(viewerId, clock.instant().truncatedTo(ChronoUnit.MICROS));
        return new MarkAllNotificationsReadPayloadView(repository.countUnread(viewerId));
    }

    private NotificationView viewOf(UUID viewerId, Optional<NotificationRow> row) {
        return row.map(r -> views(viewerId, List.of(r)).get(r.id()))
                .orElseThrow(() -> new NotFoundException("No such notification"));
    }

    /** The views of the rows that can be built; a row whose actor, check-in or comment cannot be shown is absent. */
    private Map<UUID, NotificationView> views(UUID viewerId, List<NotificationRow> rows) {
        Map<UUID, UserView> actors = profiles.users(viewerId,
                rows.stream().map(NotificationRow::actorId).filter(Objects::nonNull).distinct().toList());
        Map<UUID, CheckInView> checkInViews = checkIns.views(viewerId,
                rows.stream().map(NotificationRow::checkInId).filter(Objects::nonNull).distinct().toList());
        Map<UUID, CommentView> comments = feed.comments(viewerId,
                rows.stream().map(NotificationRow::commentId).filter(Objects::nonNull).distinct().toList());
        Map<UUID, NotificationView> result = new java.util.HashMap<>();
        for (NotificationRow row : rows) {
            UserView actor = row.actorId() == null ? null : actors.get(row.actorId());
            CheckInView checkIn = row.checkInId() == null ? null : checkInViews.get(row.checkInId());
            CommentView comment = row.commentId() == null ? null : comments.get(row.commentId());
            if ((row.actorId() != null && actor == null) || (row.checkInId() != null && checkIn == null)
                    || (row.commentId() != null && comment == null)) {
                continue;
            }
            result.put(row.id(), new NotificationView(row.id(), row.type(), row.type().target(), actor, checkIn, comment,
                    row.month(), row.badgeId(), row.challengeId(), row.createdAt(), row.readAt(), row.readAt() != null));
        }
        return result;
    }

    private static UUID requireId(String raw, String field) {
        try {
            return UUID.fromString(raw.strip());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ValidationFailedException(field, "Format");
        }
    }
}
