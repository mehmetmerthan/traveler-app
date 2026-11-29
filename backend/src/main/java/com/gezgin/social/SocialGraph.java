package com.gezgin.social;

import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.UnauthenticatedException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.social.VisibilityPolicy.BlockState;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The rules of the social graph (BR-12.2 to BR-12.6, BR-12.9): follow, request, accept, reject, cancel, unfollow, remove a
 * follower, block, unblock, and the effect of a privacy switch. Each method is one transaction (it joins the caller's, for
 * the privacy switch).
 *
 * <p>Integrity (BR-22.2): the primary keys of the three tables make a duplicate impossible; a counter changes only when its
 * row was really inserted or deleted ({@code INSERT ... ON CONFLICT DO NOTHING} and {@code DELETE} report it), and it
 * changes in the same transaction. Operations on a pair of users take the shared graph lock, then both account rows in
 * ascending id order ({@link SocialRepository}), then decide under those locks; so a follow cannot race a privacy switch,
 * a block or the other user's deletion, and no two paths lock in opposite orders.
 *
 * <p>This class has no dependency on the profile module (the profile module calls it for the privacy switch); the
 * payloads of the operations are built by {@link SocialService}.
 */
@Service
public class SocialGraph {

    /** The switch to public found requests that appeared during its own locking; the caller runs it again (see {@link #lockForPrivacyChange}). */
    public static final class PrivacyLockRetry extends RuntimeException {
        private static final long serialVersionUID = 1L;

        PrivacyLockRetry() {
            super("Privacy switch must be retried", null, false, false);
        }
    }

    private final SocialRepository repository;
    private final VisibilityPolicy policy;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    SocialGraph(SocialRepository repository, VisibilityPolicy policy, ApplicationEventPublisher events, Clock clock) {
        this.repository = repository;
        this.policy = policy;
        this.events = events;
        this.clock = clock;
    }

    /** Whole microseconds: the precision of the stored time and of the list cursors. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    /**
     * BR-12.2. Public target: an approved follow. Private target: a pending request. A repeat changes nothing.
     *
     * @return whether a follow or a request was really created (a repeat returns false)
     */
    @Transactional
    boolean follow(UUID viewerId, UUID targetId) {
        requireOther(viewerId, targetId);
        Visibility target = lockPair(viewerId, targetId);
        if (target.relationship() != ViewerRelationship.NONE) {
            return false; // FOLLOWING or REQUESTED already: a no-op that returns the current state.
        }
        Instant now = now();
        if (target.targetPrivate()) {
            if (repository.insertRequest(viewerId, targetId, now)) {
                events.publishEvent(new FollowRequestCreated(viewerId, targetId, now));
                return true;
            }
        } else if (createFollow(viewerId, targetId, now)) {
            events.publishEvent(new FollowCreated(viewerId, targetId, now));
            return true;
        }
        return false;
    }

    /** BR-12.4. A pending request is not touched. */
    @Transactional
    void unfollow(UUID viewerId, UUID targetId) {
        requireOther(viewerId, targetId);
        lockPair(viewerId, targetId);
        removeFollow(viewerId, targetId);
    }

    /** BR-12.4: the follower is neither notified nor blocked. */
    @Transactional
    void removeFollower(UUID viewerId, UUID followerId) {
        requireOther(viewerId, followerId);
        lockPair(viewerId, followerId);
        removeFollow(followerId, viewerId);
    }

    /** BR-12.3: the requester withdraws the request. */
    @Transactional
    void cancelRequest(UUID viewerId, UUID targetId) {
        requireOther(viewerId, targetId);
        lockPair(viewerId, targetId);
        repository.deleteRequest(viewerId, targetId);
    }

    /**
     * BR-12.3: the request becomes a follow and the requester is told. When there is no request but the user already
     * follows the viewer the call is a no-op success (a retry); with neither it is {@code NOT_FOUND}.
     */
    @Transactional
    void acceptRequest(UUID viewerId, UUID requesterId) {
        requireOther(viewerId, requesterId);
        lockPair(viewerId, requesterId);
        if (repository.deleteRequest(requesterId, viewerId)) {
            Instant now = now();
            createFollow(requesterId, viewerId, now);
            events.publishEvent(new FollowRequestAccepted(requesterId, viewerId, now));
        } else if (!repository.followExists(requesterId, viewerId)) {
            throw new NotFoundException("No such follow request");
        }
    }

    /** BR-12.3: the request is deleted and nobody is notified. */
    @Transactional
    void rejectRequest(UUID viewerId, UUID requesterId) {
        requireOther(viewerId, requesterId);
        lockPair(viewerId, requesterId);
        repository.deleteRequest(requesterId, viewerId);
    }

    /**
     * BR-12.9: follows and pending requests are removed in both directions, then the block is stored. Idempotent for a user
     * the viewer already blocked, also when that user blocked the viewer too (the answer must equal a plain repeat); a
     * user who blocked the viewer and was not blocked back does not exist for them.
     */
    @Transactional
    void block(UUID viewerId, UUID targetId) {
        requireOther(viewerId, targetId);
        repository.lockGraphShared();
        lockAccounts(viewerId, targetId);
        BlockState state = policy.blockState(viewerId, targetId).orElseThrow(() -> new NotFoundException("No such user"));
        if (state == BlockState.BLOCKS_VIEWER) {
            throw new NotFoundException("No such user");
        }
        for (UUID[] removed : repository.deleteFollowsBetween(viewerId, targetId)) {
            countFollowRemoved(removed[0], removed[1]);
        }
        repository.deleteRequestsBetween(viewerId, targetId);
        repository.insertBlock(viewerId, targetId, now());
    }

    /**
     * BR-12.9: removes the viewer's block and restores nothing. A user who exists and has not blocked the viewer is a
     * success (a no-op when the viewer had no block). A user who blocked the viewer and whom the viewer did not block is
     * {@code NOT_FOUND}, exactly like an unknown or suspended user: success would prove that the user exists and blocked
     * the viewer (BR-12.7 "not found").
     */
    @Transactional
    void unblock(UUID viewerId, UUID targetId) {
        requireOther(viewerId, targetId);
        repository.lockGraphShared();
        lockAccounts(viewerId, targetId);
        BlockState state = policy.blockState(viewerId, targetId).orElseThrow(() -> new NotFoundException("No such user"));
        if (state == BlockState.BLOCKS_VIEWER) {
            throw new NotFoundException("No such user");
        }
        repository.deleteBlock(viewerId, targetId);
    }

    // ---- privacy switch (BR-12.6) ---------------------------------------------------------

    /**
     * First step of a privacy change; the caller then stores the flag and, for a switch to public, calls
     * {@link #acceptPendingRequests}. Taking the locks first is what keeps a follow from reading the old flag after the
     * switch: a follow of the account waits for this transaction.
     *
     * <p>To private, or to public with no pending request: the account row of the user only (a follow of the account
     * needs that row, so it waits). To public with pending requests: the exclusive graph lock (no pair operation runs or
     * starts), then the account rows of the user and of every requester in one statement in ascending order. The
     * exclusive lock is what makes that safe: the user's row alone is not enough, because a pair operation of a requester
     * may hold the requester's row and wait for the user's, while this transaction would wait for the requester's row
     * (a deadlock); with the exclusive lock no pair operation is in flight. It is taken only when requests exist, so
     * the common switch (nobody asked) never stalls the system.
     *
     * <p>The read of the requests happens before the user's row is locked, so a request may be created and committed in
     * between. After the lock the requests are read again (none can appear any more: creating one needs this row). If there
     * are some, this transaction must not go on without the exclusive lock (it would delete the request rows and then want
     * the requester's stats row, while a deletion of that requester holds its stats row and wants the request row), and the
     * exclusive lock cannot be taken after a row lock without breaking the lock order: so it throws {@link PrivacyLockRetry}
     * and the caller runs the whole switch again in a new transaction, which then takes the exclusive branch.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockForPrivacyChange(UUID userId, boolean becomesPrivate) {
        List<UUID> pending = becomesPrivate ? List.of() : repository.requesters(userId);
        if (pending.isEmpty()) {
            repository.lockAccounts(List.of(userId));
            if (!becomesPrivate && !repository.requesters(userId).isEmpty()) {
                throw new PrivacyLockRetry();
            }
            return;
        }
        repository.lockGraphExclusive();
        TreeSet<UUID> accounts = new TreeSet<>(repository.requesters(userId));
        accounts.add(userId);
        repository.lockAccounts(accounts);
    }

    /**
     * BR-12.6: every pending request of a user whose account became public is accepted at once. Each requester gets
     * {@link FollowRequestAccepted}; the user gets no {@code NEW_FOLLOWER} for them. Call after
     * {@link #lockForPrivacyChange}.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void acceptPendingRequests(UUID userId) {
        List<UUID> requesters = repository.deleteRequestsTo(userId);
        if (requesters.isEmpty()) {
            return;
        }
        Instant now = now();
        TreeSet<UUID> stats = new TreeSet<>(requesters);
        stats.add(userId);
        repository.lockStats(stats);
        List<UUID> accepted = new ArrayList<>();
        for (UUID requester : requesters) {
            if (repository.insertFollow(requester, userId, now)) {
                repository.adjustCounters(requester, 0, 1);
                accepted.add(requester);
            }
        }
        repository.adjustCounters(userId, accepted.size(), 0);
        accepted.forEach(requester -> events.publishEvent(new FollowRequestAccepted(requester, userId, now)));
    }

    // ---- account deletion (BR-16.11) ------------------------------------------------------

    /**
     * Taken before the deleting account's row is locked (see {@code AccountDataEraser.prepare}): account deletions run one
     * after the other, so two users who follow each other cannot meet in the counters of the same rows.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void beforeErase() {
        repository.lockAccountDeletions();
    }

    /**
     * Removes every follow, request and block of the user and corrects the counters of the other users in the same
     * transaction (DATA_MODEL section 9). The user's own counters go with the account.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void erase(UUID userId) {
        List<UUID> followers = repository.followersOf(userId);
        List<UUID> followees = repository.followeesOf(userId);
        TreeSet<UUID> others = new TreeSet<>(followers);
        others.addAll(followees);
        others.add(userId);
        repository.lockStats(others);
        followers.forEach(follower -> repository.adjustCounters(follower, 0, -1));
        followees.forEach(followee -> repository.adjustCounters(followee, -1, 0));
        repository.deleteAllOf(userId);
    }

    // ---- helpers --------------------------------------------------------------------------

    private static void requireOther(UUID viewerId, UUID otherId) {
        if (viewerId.equals(otherId)) {
            throw new ValidationFailedException("userId", "NotSelf");
        }
    }

    /**
     * Takes the shared graph lock and both account rows, then reads the target as the viewer sees it: a user who does not
     * exist for the viewer (unknown, deleted meanwhile, suspended, blocked either way) is {@code NOT_FOUND}.
     */
    private Visibility lockPair(UUID viewerId, UUID targetId) {
        repository.lockGraphShared();
        lockAccounts(viewerId, targetId);
        return policy.of(viewerId, targetId).orElseThrow(() -> new NotFoundException("No such user"));
    }

    private void lockAccounts(UUID viewerId, UUID targetId) {
        List<UUID> locked = repository.lockAccounts(new TreeSet<>(List.of(viewerId, targetId)));
        if (!locked.contains(viewerId)) {
            throw new UnauthenticatedException();
        }
        if (!locked.contains(targetId)) {
            throw new NotFoundException("No such user");
        }
    }

    /** Stores the follow, drops a request of the same pair and counts it; false when the follow existed. */
    private boolean createFollow(UUID followerId, UUID followeeId, Instant now) {
        repository.deleteRequest(followerId, followeeId);
        if (!repository.insertFollow(followerId, followeeId, now)) {
            return false;
        }
        adjustBoth(followerId, followeeId, 1);
        return true;
    }

    private void removeFollow(UUID followerId, UUID followeeId) {
        if (repository.deleteFollow(followerId, followeeId)) {
            countFollowRemoved(followerId, followeeId);
        }
    }

    private void countFollowRemoved(UUID followerId, UUID followeeId) {
        adjustBoth(followerId, followeeId, -1);
    }

    /**
     * One follow more or less: following of the follower and followers of the followee. Both stats rows are locked first
     * with the database's own ordering, the one every other path uses ({@code ORDER BY} on the uuid, not Java's signed
     * comparison), so two operations on overlapping users cannot lock in opposite orders.
     */
    private void adjustBoth(UUID followerId, UUID followeeId, int delta) {
        repository.lockStats(List.of(followerId, followeeId));
        repository.adjustCounters(followerId, 0, delta);
        repository.adjustCounters(followeeId, delta, 0);
    }
}
