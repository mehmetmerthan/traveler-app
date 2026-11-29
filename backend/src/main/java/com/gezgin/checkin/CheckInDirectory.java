package com.gezgin.checkin;

import com.gezgin.checkin.CheckInRepository.CheckInRow;
import com.gezgin.checkin.CheckInViews.CheckInConnectionView;
import com.gezgin.checkin.CheckInViews.CheckInView;
import com.gezgin.common.error.UnauthenticatedException;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The public interface of the check-in module for the feed module (home feed, likes, comments): which check-in a viewer may
 * interact with, the counters on it, and its view. Every method that returns or locks a check-in applies the visibility
 * policy (BR-13.2, BR-13.4): a deleted, hidden, blocked or suspended author's check-in is absent, exactly like an unknown
 * id.
 */
@Component
public class CheckInDirectory {

    /** A check-in the viewer may see: its id and its owner. */
    public record Target(UUID id, UUID ownerId) {}

    private final CheckInRepository repository;
    private final CheckInAccess access;
    private final CheckInQueries queries;
    private final CheckInViewAssembler assembler;

    CheckInDirectory(CheckInRepository repository, CheckInAccess access, CheckInQueries queries,
            CheckInViewAssembler assembler) {
        this.repository = repository;
        this.access = access;
        this.queries = queries;
        this.assembler = assembler;
    }

    /** The home feed of the viewer (BR-13.1). */
    public CheckInConnectionView homeFeed(UUID viewerId, Integer first, String after) {
        return queries.homeFeed(viewerId, first, after);
    }

    /** The check-in when it exists, is not deleted and the viewer may see it; for reads (no lock). */
    @Transactional(readOnly = true)
    public Optional<Target> findVisible(UUID viewerId, UUID checkInId) {
        return repository.find(checkInId)
                .filter(row -> !row.deleted() && access.mayView(viewerId, row.userId()))
                .map(row -> new Target(row.id(), row.userId()));
    }

    /** The check-in that holds the photo (its media id, {@code Photo.id}) when the viewer may see that check-in, for reports. */
    @Transactional(readOnly = true)
    public Optional<Target> findVisibleByPhoto(UUID viewerId, UUID photoId) {
        return repository.checkInOfPhoto(photoId).flatMap(checkInId -> findVisible(viewerId, checkInId));
    }

    /**
     * Like {@link #findVisible}, for a write that changes a like or a comment and the counters of the check-in. It takes the
     * locks of DATA_MODEL section 10 in order, each before anything that could wait for it: the viewer's account row ({@code
     * FOR NO KEY UPDATE}: waits for the viewer's own deletion and serializes the viewer's own writes), the owner's account row
     * ({@code FOR KEY SHARE}: waits for the owner's deletion, never for other likers), then the check-in row, and decides
     * visibility only under those locks. So a like or a comment cannot land on a check-in that is being deleted, and a
     * counter always equals the rows (BR-14.1, BR-14.5, BR-22).
     *
     * @throws UnauthenticatedException when the viewer's account is gone (deleted meanwhile)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Target> lockVisible(UUID viewerId, UUID checkInId) {
        Optional<CheckInRow> read = repository.find(checkInId);
        if (read.isEmpty() || read.get().deleted()) {
            return Optional.empty();
        }
        UUID ownerId = read.get().userId();
        if (!repository.lockAccount(viewerId)) {
            throw new UnauthenticatedException();
        }
        if (!ownerId.equals(viewerId) && !repository.holdAccount(ownerId)) {
            return Optional.empty();
        }
        return repository.findForUpdate(checkInId)
                .filter(row -> !row.deleted() && access.mayView(viewerId, row.userId()))
                .map(row -> new Target(row.id(), row.userId()));
    }

    /**
     * The lock of a moderator's change to a check-in's comments (P6-01): the owner's account row {@code FOR KEY SHARE}, then the
     * check-in row, the order of {@link #lockVisible} without a viewer and without the visibility policy (a moderator sees every
     * check-in). Empty when the check-in is deleted or its owner is gone.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Target> lockForModeration(UUID checkInId) {
        Optional<CheckInRow> read = repository.find(checkInId);
        if (read.isEmpty() || read.get().deleted() || !repository.holdAccount(read.get().userId())) {
            return Optional.empty();
        }
        return repository.findForUpdate(checkInId).filter(row -> !row.deleted())
                .map(row -> new Target(row.id(), row.userId()));
    }

    /** Adds {@code delta} to {@code like_count}; the caller holds the lock from {@link #lockVisible}. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void addLikes(UUID checkInId, int delta) {
        repository.adjustCounts(checkInId, delta, 0);
    }

    /** Adds {@code delta} to {@code comment_count}; the caller holds the lock from {@link #lockVisible}. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void addComments(UUID checkInId, int delta) {
        repository.adjustCounts(checkInId, 0, delta);
    }

    /**
     * Account deletion: locks the given check-ins in ascending id order and returns those not owned by {@code erasedUserId}
     * (the user's own check-ins are being deleted and their counters do not matter). Call it before any counter is changed.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<UUID> lockOthersCheckIns(Collection<UUID> checkInIds, UUID erasedUserId) {
        return repository.lockOthers(checkInIds, erasedUserId);
    }

    /** Account deletion: adds the deltas to the counters of a check-in that {@link #lockOthersCheckIns} locked. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void addCounts(UUID checkInId, int likesDelta, int commentsDelta) {
        repository.adjustCounts(checkInId, likesDelta, commentsDelta);
    }

    /**
     * The place of each of the user's own check-ins among {@code checkInIds}, deleted ones included, in one query, for the
     * owner of a ledger row to label it. Check-ins of other users and unknown ids are absent.
     */
    @Transactional(readOnly = true)
    public java.util.Map<UUID, UUID> placeIdsOf(UUID userId, Collection<UUID> checkInIds) {
        return repository.placeIdsOf(userId, checkInIds);
    }

    /** The views of many check-ins as the viewer sees them; a deleted or hidden one is absent from the map. */
    @Transactional(readOnly = true)
    public java.util.Map<UUID, CheckInView> views(UUID viewerId, Collection<UUID> checkInIds) {
        List<CheckInRow> rows = checkInIds.stream().distinct().map(repository::find).flatMap(Optional::stream)
                .filter(row -> !row.deleted() && access.mayView(viewerId, row.userId())).toList();
        java.util.Map<UUID, CheckInView> result = new java.util.HashMap<>();
        for (CheckInView view : assembler.assemble(viewerId, rows)) {
            result.put(view.id(), view);
        }
        return result;
    }

    /** The view of a check-in as the viewer sees it, or empty when it is deleted or hidden from the viewer. */
    @Transactional(readOnly = true)
    public Optional<CheckInView> view(UUID viewerId, UUID checkInId) {
        return repository.find(checkInId)
                .filter(row -> !row.deleted() && access.mayView(viewerId, row.userId()))
                .flatMap(row -> assembler.assembleOne(viewerId, row));
    }
}
