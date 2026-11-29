package com.gezgin.moderation;

import com.gezgin.checkin.CheckInDirectory;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.RateLimitedException;
import com.gezgin.common.error.UnauthenticatedException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.error.ValidationFailedException.FieldViolation;
import com.gezgin.common.settings.RuntimeSettings;
import com.gezgin.common.settings.Settings;
import com.gezgin.feed.FeedDirectory;
import com.gezgin.feed.FeedViews.CommentView;
import com.gezgin.moderation.ReportTypes.ReportContentInput;
import com.gezgin.moderation.ReportTypes.ReportPayload;
import com.gezgin.moderation.ReportTypes.ReportStatus;
import com.gezgin.moderation.ReportTypes.ReportTargetType;
import com.gezgin.social.VisibilityPolicy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reports on users, check-ins, comments and photos (BR-20.1, BR-20.2, PRD section 27). Order of the checks (API_CONTRACT
 * section 10): the input, then whether the target exists and is visible to the reporter (anything else is NOT_FOUND, like
 * everywhere), then an existing OPEN report of the reporter on the target (answered, nothing changes, not counted), then the
 * rate limit, then the insert. Visibility is never decided here: a user by the {@link VisibilityPolicy}, a check-in, a photo
 * and a comment through the directories of the modules that own them, which apply it.
 *
 * <p>One reporter's reports are serialized by the reporter's account row lock, so the limit counts exactly and a duplicate
 * request finds the first one's report; the partial unique index {@code uq_report_open} is the final guard.
 */
@Service
class ReportService {

    static final int MAX_NOTE = 500;
    private static final Duration WINDOW = Duration.ofHours(1);

    /** A reportable target as the reporter sees it: whose content it is. */
    private record Subject(UUID ownerId) {}

    private final ReportRepository repository;
    private final VisibilityPolicy policy;
    private final CheckInDirectory checkIns;
    private final FeedDirectory comments;
    private final RuntimeSettings settings;
    private final Clock clock;

    ReportService(ReportRepository repository, VisibilityPolicy policy, CheckInDirectory checkIns,
            FeedDirectory comments, RuntimeSettings settings, Clock clock) {
        this.repository = repository;
        this.policy = policy;
        this.checkIns = checkIns;
        this.comments = comments;
        this.settings = settings;
        this.clock = clock;
    }

    @Transactional
    ReportPayload report(UUID reporterId, ReportContentInput input) {
        List<FieldViolation> violations = new ArrayList<>();
        UUID targetId = parseId(input.targetId(), violations);
        String note = note(input.note(), violations);
        if (!violations.isEmpty()) {
            throw new ValidationFailedException(violations);
        }
        ReportTargetType type = input.targetType();

        UUID ownerId = type == ReportTargetType.USER && targetId.equals(reporterId) ? reporterId
                : subject(reporterId, type, targetId).orElseThrow(() -> new NotFoundException("No such target")).ownerId();
        if (ownerId.equals(reporterId)) {
            throw new ValidationFailedException("targetId", "OwnContent");
        }

        if (!repository.lockReporter(reporterId)) {
            throw new UnauthenticatedException();
        }
        Optional<UUID> existing = repository.findOpen(reporterId, type, targetId);
        if (existing.isPresent()) {
            return payload(existing.get(), true);
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        limit(reporterId, now);
        Optional<UUID> created = repository.insert(reporterId, ownerId, type, targetId, input.reason(), note, now);
        if (created.isPresent()) {
            return payload(created.get(), false);
        }
        // Lost a race that the row lock did not prevent (an administrator resolved or a retry crossed): answer the open one.
        return payload(repository.findOpen(reporterId, type, targetId).orElseThrow(), true);
    }

    /** The owner of the target when it exists and the reporter may see it. */
    private Optional<Subject> subject(UUID reporterId, ReportTargetType type, UUID targetId) {
        return switch (type) {
            case USER -> policy.of(reporterId, targetId).map(visibility -> new Subject(targetId));
            case CHECKIN -> checkIns.findVisible(reporterId, targetId).map(target -> new Subject(target.ownerId()));
            case PHOTO -> checkIns.findVisibleByPhoto(reporterId, targetId).map(target -> new Subject(target.ownerId()));
            case COMMENT -> {
                CommentView comment = comments.comments(reporterId, List.of(targetId)).get(targetId);
                // The comment must belong to a check-in the reporter may see, and its author must exist for the reporter
                // (FeedDirectory leaves a comment with a hidden author out).
                yield comment == null || checkIns.findVisible(reporterId, comment.checkInId()).isEmpty()
                        ? Optional.empty() : Optional.of(new Subject(comment.author().id()));
            }
        };
    }

    /** BR-20.1 rate limit: at most {@code report.maxPerHour} new reports per user in a sliding hour. */
    private void limit(UUID reporterId, Instant now) {
        int max = settings.get(Settings.REPORT_MAX_PER_HOUR);
        Instant since = now.minus(WINDOW);
        int count = repository.countSince(reporterId, since);
        if (count < max) {
            return;
        }
        long retryAfter = max == 0 ? WINDOW.toSeconds()
                : repository.nthOldestSince(reporterId, since, count - max)
                        .map(oldest -> Math.max(1, secondsUp(Duration.between(now, oldest.plus(WINDOW))))).orElse(1L);
        throw new RateLimitedException(retryAfter);
    }

    private static long secondsUp(Duration duration) {
        return duration.toSeconds() + (duration.toNanosPart() > 0 ? 1 : 0);
    }

    private static ReportPayload payload(UUID id, boolean already) {
        return new ReportPayload(id, ReportStatus.OPEN, already);
    }

    private static UUID parseId(String raw, List<FieldViolation> violations) {
        try {
            return UUID.fromString(raw.strip());
        } catch (IllegalArgumentException | NullPointerException e) {
            violations.add(new FieldViolation("targetId", "Format"));
            return null;
        }
    }

    /** The trimmed note, null when empty; more than 500 code points is a {@code Size} violation. */
    private static String note(String raw, List<FieldViolation> violations) {
        String note = raw == null ? "" : raw.strip();
        if (note.codePointCount(0, note.length()) > MAX_NOTE) {
            violations.add(new FieldViolation("note", "Size"));
        }
        return note.isEmpty() ? null : note;
    }
}
