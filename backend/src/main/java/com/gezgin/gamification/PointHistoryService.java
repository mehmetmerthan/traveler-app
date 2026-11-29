package com.gezgin.gamification;

import com.gezgin.checkin.CheckInDirectory;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.common.graphql.TimeIdCursor;
import com.gezgin.gamification.GamificationViews.PointTransactionConnectionView;
import com.gezgin.gamification.GamificationViews.PointTransactionEdgeView;
import com.gezgin.gamification.GamificationViews.PointTransactionView;
import com.gezgin.gamification.PointRepository.HistoryRow;
import com.gezgin.place.PlaceDirectory;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code pointHistory} (API_CONTRACT section 10, D-074): the viewer's own ledger, newest first, with the totals. There is
 * no way to name another user, so nothing of anyone else's can be reached. Labels come from the sibling modules' public
 * directories; the badge and the challenge title of a row are resolved by P5-03 and P5-04 from the row's source.
 */
@Service
class PointHistoryService {

    static final int DEFAULT_PAGE_SIZE = 20;
    static final int MAX_PAGE_SIZE = 50;

    /** The earned-badge records the page's badge rows are about (the user's own, so nothing of anyone else's is read). */
    private Map<UUID, BadgeRepository.EarnedRow> earnedBadgesOf(UUID viewerId, List<HistoryRow> page) {
        Set<UUID> ids = new HashSet<>();
        for (HistoryRow row : page) {
            Subject subject = Subject.of(row);
            if (subject.type() == PointSourceType.EARNED_BADGE) {
                ids.add(earnedId(subject));
            }
        }
        return badgeRepository.earnedByIds(viewerId, ids);
    }

    /** The earned-badge id of a badge source; a ledger row written with another kind of id has no badge (a null key matches nothing). */
    private static UUID earnedId(Subject subject) {
        try {
            return UUID.fromString(subject.id());
        } catch (IllegalArgumentException e) {
            return new UUID(0, 0);
        }
    }

    private static com.gezgin.gamification.GamificationViews.BadgeView badge(BadgeCatalog catalog,
            Map<UUID, BadgeRepository.EarnedRow> earned, Subject subject) {
        if (subject.type() != PointSourceType.EARNED_BADGE || catalog == null) {
            return null;
        }
        BadgeRepository.EarnedRow row = earned.get(earnedId(subject));
        return row == null ? null : catalog.view(row.badgeId(), row.month());
    }

    /** The titles of the challenges the page's rows are about (the instance ids are in the viewer's own ledger rows). */
    private Map<UUID, String> challengeTitles(List<HistoryRow> page) {
        List<UUID> ids = new ArrayList<>();
        for (HistoryRow row : page) {
            UUID id = challengeId(Subject.of(row));
            if (id != null && !ids.contains(id)) {
                ids.add(id);
            }
        }
        return ids.isEmpty() ? Map.of() : challengeQueries.titles(ids);
    }

    private static String challengeTitle(Map<UUID, String> titles, Subject subject) {
        UUID id = challengeId(subject);
        return id == null ? null : titles.get(id);
    }

    /** The challenge instance of a challenge source (the source id is the instance id, the user is part of the key); null otherwise. */
    private static UUID challengeId(Subject subject) {
        if (subject.type() != PointSourceType.USER_CHALLENGE) {
            return null;
        }
        try {
            return UUID.fromString(subject.id());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** What a row is about: its own source, or for a reversal the source of the award it takes back. */
    private record Subject(PointSourceType type, String id) {

        static Subject of(HistoryRow row) {
            return row.reversedSourceType() != null
                    ? new Subject(row.reversedSourceType(), row.reversedSourceId())
                    : new Subject(row.sourceType(), row.sourceId());
        }

        /** The check-in of a check-in source. */
        UUID checkInId() {
            return type == PointSourceType.CHECKIN ? UUID.fromString(id) : null;
        }

        /** The place of a first-visit source ({@code <generation>:<place id>}). */
        UUID placeId() {
            return type == PointSourceType.PLACE ? UUID.fromString(id.substring(id.indexOf(':') + 1)) : null;
        }
    }

    private final PointRepository repository;
    private final PointLedger ledger;
    private final CheckInDirectory checkIns;
    private final PlaceDirectory places;
    private final BadgeRepository badgeRepository;
    private final BadgeQueries badgeQueries;
    private final ChallengeQueries challengeQueries;
    private final Clock clock;

    PointHistoryService(PointRepository repository, PointLedger ledger, CheckInDirectory checkIns, PlaceDirectory places,
            BadgeRepository badgeRepository, BadgeQueries badgeQueries, ChallengeQueries challengeQueries, Clock clock) {
        this.challengeQueries = challengeQueries;
        this.badgeRepository = badgeRepository;
        this.badgeQueries = badgeQueries;
        this.repository = repository;
        this.ledger = ledger;
        this.checkIns = checkIns;
        this.places = places;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    PointTransactionConnectionView page(UUID viewerId, Integer first, String after) {
        int size = first == null ? DEFAULT_PAGE_SIZE : first;
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationFailedException("first", "Range");
        }
        TimeIdCursor cursor = TimeIdCursor.decode(after);
        List<HistoryRow> rows = repository.history(viewerId, cursor == null ? null : cursor.time(),
                cursor == null ? null : cursor.id(), size + 1);
        boolean hasNext = rows.size() > size;
        List<HistoryRow> page = hasNext ? rows.subList(0, size) : rows;

        // The ids come from the viewer's own ledger rows only, so the lookups reveal nothing of anyone else's.
        Set<UUID> checkInIds = new HashSet<>();
        for (HistoryRow row : page) {
            UUID checkInId = Subject.of(row).checkInId();
            if (checkInId != null) {
                checkInIds.add(checkInId);
            }
        }
        Map<UUID, UUID> placeOfCheckIn = checkIns.placeIdsOf(viewerId, checkInIds);
        Set<UUID> placeIds = new HashSet<>(placeOfCheckIn.values());
        for (HistoryRow row : page) {
            UUID placeId = Subject.of(row).placeId();
            if (placeId != null) {
                placeIds.add(placeId);
            }
        }
        Map<UUID, String> names = places.names(placeIds);
        Map<UUID, BadgeRepository.EarnedRow> earnedBadges = earnedBadgesOf(viewerId, page);
        BadgeCatalog catalog = earnedBadges.isEmpty() ? null : badgeQueries.catalog();

        Map<UUID, String> titles = challengeTitles(page);

        List<PointTransactionEdgeView> edges = new ArrayList<>();
        for (HistoryRow row : page) {
            Subject subject = Subject.of(row);
            UUID placeId = subject.placeId() != null ? subject.placeId() : placeOfCheckIn.get(subject.checkInId());
            edges.add(new PointTransactionEdgeView(TimeIdCursor.of(row.createdAt(), row.id()).encode(),
                    new PointTransactionView(row.id(), row.amount(), row.reason(), row.reversedReason(), row.createdAt(),
                            row.month(), placeId == null ? null : names.get(placeId), badge(catalog, earnedBadges, subject), challengeTitle(titles, subject),
                            subject.type(), subject.id())));
        }
        HistoryRow last = page.isEmpty() ? null : page.get(page.size() - 1);
        String end = last == null ? null : TimeIdCursor.of(last.createdAt(), last.id()).encode();
        return new PointTransactionConnectionView(edges, new PageInfoView(hasNext && end != null, end),
                (int) repository.totalPoints(viewerId),
                (int) repository.monthlyPoints(viewerId, ledger.monthOf(clock.instant())));
    }
}
