package com.gezgin.feed;

import com.gezgin.checkin.CheckInDirectory;
import com.gezgin.checkin.CheckInDirectory.Target;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.feed.FeedRepository.CommentRow;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admin face of comments (ADM-6): removes a comment as the author's or the owner's delete does (BR-14.5): the row is marked
 * deleted and {@code comment_count} of the check-in is corrected in the same transaction, under the locks of
 * {@link CheckInDirectory#lockForModeration} (the owner's account, then the check-in). The caller (the admin module) checks the
 * role and writes the audit row.
 */
@Service
public class CommentModeration {

    private final FeedRepository repository;
    private final CheckInDirectory checkIns;
    private final Clock clock;

    CommentModeration(FeedRepository repository, CheckInDirectory checkIns, Clock clock) {
        this.repository = repository;
        this.checkIns = checkIns;
        this.clock = clock;
    }

    /**
     * Deletes the comment.
     *
     * @return true when the comment was live and is deleted now; false when it was already deleted or its check-in is gone
     * @throws NotFoundException for an unknown comment
     */
    @Transactional
    public boolean removeComment(UUID commentId) {
        CommentRow first = repository.findComment(commentId).orElseThrow(() -> new NotFoundException("No such comment"));
        Optional<Target> target = checkIns.lockForModeration(first.checkInId());
        if (target.isEmpty()) {
            return false;
        }
        // Read again under the check-in lock: every change of a comment holds it.
        CommentRow row = repository.findComment(commentId).orElseThrow(() -> new NotFoundException("No such comment"));
        if (row.deleted()
                || !repository.softDeleteComment(commentId, clock.instant().truncatedTo(ChronoUnit.MICROS))) {
            return false;
        }
        checkIns.addComments(row.checkInId(), -1);
        return true;
    }
}
