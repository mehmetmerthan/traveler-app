package com.gezgin.feed;

import com.gezgin.checkin.CheckInDirectory;
import com.gezgin.feed.FeedRepository.ErasedComment;
import com.gezgin.identity.AccountDataEraser;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Account deletion (BR-16.11, DATA_MODEL sections 9 and 10, D-049): removes the likes and comments of the user and corrects
 * the counters on the check-ins of OTHER users in the same transaction. The likes and comments on the user's own check-ins go
 * with those check-ins (the check-in eraser, order 15, deletes them and the foreign keys cascade), so their counters do not
 * matter.
 *
 * <p>Order 26: after the social eraser (25). The lock order of DATA_MODEL section 10 puts every statistics row before every
 * check-in row, and the social eraser locks statistics rows of other users; this eraser locks check-in rows of other users.
 * Run before it, it would hold a check-in row while waiting for a statistics row that a check-in delete of the same owner holds
 * while waiting for that check-in row. Run after it, nothing here is followed by a statistics lock. {@link #prepare} takes
 * its own advisory lock before any row lock, so deletions that touch other users' counters run one after the other.
 */
@Component
@Order(26)
class FeedAccountEraser implements AccountDataEraser {

    private final FeedRepository repository;
    private final CheckInDirectory checkIns;

    FeedAccountEraser(FeedRepository repository, CheckInDirectory checkIns) {
        this.repository = repository;
        this.checkIns = checkIns;
    }

    @Override
    public void prepare(UUID userId) {
        repository.lockAccountDeletions();
    }

    @Override
    public void erase(UUID userId) {
        // First lock the check-ins of other users that carry a counter this user feeds, in ascending id order; nobody can add
        // a like or comment of this user meanwhile (the account row is locked), and anybody who changes a counter waits.
        List<UUID> touched = repository.checkInsTouchedBy(userId);
        Set<UUID> locked = Set.copyOf(checkIns.lockOthersCheckIns(touched, userId));
        Map<UUID, int[]> deltas = new HashMap<>();
        for (UUID checkInId : repository.deleteLikesOf(userId)) {
            if (locked.contains(checkInId)) {
                deltas.computeIfAbsent(checkInId, id -> new int[2])[0]--;
            }
        }
        for (ErasedComment comment : repository.deleteCommentsOf(userId)) {
            if (comment.counted() && locked.contains(comment.checkInId())) {
                deltas.computeIfAbsent(comment.checkInId(), id -> new int[2])[1]--;
            }
        }
        deltas.forEach((checkInId, delta) -> checkIns.addCounts(checkInId, delta[0], delta[1]));
    }
}
