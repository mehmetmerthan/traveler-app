package com.gezgin.gamification;

import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.common.graphql.RankCursor;
import com.gezgin.common.settings.RuntimeSettings;
import com.gezgin.common.settings.Settings;
import com.gezgin.gamification.BadgeRepository.EarnedRow;
import com.gezgin.gamification.GamificationViews.BadgeProgressView;
import com.gezgin.gamification.GamificationViews.LeaderboardAudience;
import com.gezgin.gamification.GamificationViews.LeaderboardConnectionView;
import com.gezgin.gamification.GamificationViews.LeaderboardEdgeView;
import com.gezgin.gamification.GamificationViews.LeaderboardEntryView;
import com.gezgin.gamification.GamificationViews.LeaderboardPeriod;
import com.gezgin.gamification.GamificationViews.LeaderboardViewerView;
import com.gezgin.gamification.GamificationViews.UserBadgeView;
import com.gezgin.gamification.LeaderboardRepository.Position;
import com.gezgin.gamification.LeaderboardRepository.Row;
import com.gezgin.profile.ProfileDirectory;
import com.gezgin.profile.ProfileViews.UserView;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The four leaderboard views (BR-10, PRD section 21): audience {@code GLOBAL} or {@code FRIENDS}, period {@code THIS_MONTH} or
 * {@code ALL_TIME}.
 *
 * <p><b>Ranks (D-074, confirmed in P5-05).</b> A rank is the dense position (BR-10.5) in the list <em>the viewer</em> can see:
 * the users hidden from the viewer (blocked either way, suspended) are not in it, so for the viewer the ranks are 1..n without
 * a gap and the viewer's own rank equals the position of their own row. A gap, or a rank that counted a hidden user, would tell
 * the viewer that someone is there who blocked them. The price is that two viewers may see different ranks for the same user
 * when their blocks differ; the frozen monthly archive ({@link LeaderboardArchive}) has no viewer and counts every ranked
 * user. A page continues from an opaque keyset cursor that carries the last rank and the last position (points, time, user id):
 * the rank of the next row is the cursor's rank plus one, without counting what lies before.
 *
 * <p><b>Consistency.</b> One read-only {@code REPEATABLE READ} transaction per call, so the page and the viewer's own rank come
 * from one snapshot.
 *
 * <p><b>Privacy (BR-10.8, BR-12.7).</b> Every user is built by the profile module through the policy, so a private account is a row
 * with its basic profile and {@code isContentHidden}; its special badge is badge content and is shown only when the viewer may see
 * the user's content. The viewer's own row and entry always show the viewer's badge.
 */
@Service
class LeaderboardService {

    static final int MAX_PAGE_SIZE = 50;
    /** The largest rank a cursor may carry (a forged cursor cannot overflow the rank arithmetic). */
    private static final long MAX_CURSOR_RANK = 1_000_000_000L;
    private static final long MAX_MICROS = 253_402_300_799_999_999L;

    private final LeaderboardRepository repository;
    private final BadgeRepository badges;
    private final BadgeQueries badgeQueries;
    private final ProfileDirectory profiles;
    private final PointLedger ledger;
    private final Clock clock;
    private final RuntimeSettings settings;

    LeaderboardService(LeaderboardRepository repository, BadgeRepository badges, BadgeQueries badgeQueries,
            ProfileDirectory profiles, PointLedger ledger, Clock clock, RuntimeSettings settings) {
        this.settings = settings;
        this.repository = repository;
        this.badges = badges;
        this.badgeQueries = badgeQueries;
        this.profiles = profiles;
        this.ledger = ledger;
        this.clock = clock;
    }

    /** The cursor's content: the rank of the last row of the previous page and its position. */
    private record Cursor(long rank, Position position) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    LeaderboardConnectionView leaderboard(UUID viewerId, LeaderboardAudience audience, LeaderboardPeriod period, Integer first,
            String after) {
        // BR-2 "leaderboard.pageSize" is the default page of this query (read on every request, clamped to the contract's 1 to 50);
        // an explicit first is validated against the same range.
        int size = first == null ? Math.max(1, Math.min(MAX_PAGE_SIZE, settings.get(Settings.LEADERBOARD_PAGE_SIZE))) : first;
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationFailedException("first", "Range");
        }
        Cursor cursor = decode(after);
        String month = period == LeaderboardPeriod.THIS_MONTH ? ledger.monthOf(clock.instant()) : null;

        List<Row> rows = repository.page(viewerId, audience, period, month, cursor == null ? null : cursor.position(), size + 1);
        boolean hasNext = rows.size() > size;
        List<Row> page = hasNext ? rows.subList(0, size) : rows;
        long firstRank = cursor == null ? 1 : cursor.rank() + 1;

        Map<UUID, UserView> users = profiles.users(viewerId, page.stream().map(Row::userId).toList());
        Set<UUID> badgeOwners = new LinkedHashSet<>();
        for (Row row : page) {
            UserView user = users.get(row.userId());
            if (user != null && (row.userId().equals(viewerId) || user.visibility().canSeeContent())) {
                badgeOwners.add(row.userId());
            }
        }
        badgeOwners.add(viewerId);
        Map<UUID, EarnedRow> special = badges.latestMonthlyOf(badgeOwners);
        BadgeCatalog catalog = special.isEmpty() ? null : badgeQueries.catalog();

        Edges built = edges(page, firstRank, users, badgeOwners, row -> badge(catalog, special.get(row.userId())));
        String end = built.endCursor();
        return new LeaderboardConnectionView(audience, period, month, built.edges(), new PageInfoView(hasNext && end != null, end),
                viewer(viewerId, audience, period, month, badge(catalog, special.get(viewerId))));
    }

    /** The edges of a page and the cursor of the last one. */
    record Edges(List<LeaderboardEdgeView> edges, String endCursor) {}

    /**
     * Builds the edges. A row whose user the policy no longer shows is dropped before anything about it is used: it takes no rank
     * (ranks stay dense over what is shown) and the end cursor is that of the last row that became an edge, so a cursor never carries
     * the id, points or time of a hidden user. The next page then starts after the last shown row and drops the hidden one again.
     */
    static Edges edges(List<Row> page, long firstRank, Map<UUID, UserView> users, Set<UUID> badgeOwners,
            java.util.function.Function<Row, UserBadgeView> badgeOf) {
        List<LeaderboardEdgeView> edges = new ArrayList<>();
        String end = null;
        long rank = firstRank;
        for (Row row : page) {
            UserView user = users.get(row.userId());
            if (user == null) {
                continue;
            }
            end = encode(rank, row);
            edges.add(new LeaderboardEdgeView(end, new LeaderboardEntryView((int) rank, user, row.points(),
                    badgeOwners.contains(row.userId()) ? badgeOf.apply(row) : null)));
            rank++;
        }
        return new Edges(edges, end);
    }

    /** BR-10.6: the viewer's own rank among the rows the viewer sees, or unranked with 0 points. */
    private LeaderboardViewerView viewer(UUID viewerId, LeaderboardAudience audience, LeaderboardPeriod period, String month,
            UserBadgeView specialBadge) {
        Optional<Row> own = repository.own(viewerId, period, month);
        if (own.isEmpty()) {
            return new LeaderboardViewerView(false, null, 0, specialBadge);
        }
        Row row = own.get();
        long ahead = repository.countAhead(viewerId, audience, period, month,
                new Position(row.points(), row.changedAt(), viewerId));
        return new LeaderboardViewerView(true, (int) (ahead + 1), row.points(), specialBadge);
    }

    /** The monthly winner badge as a {@code UserBadge}: earned, the month it was won, its single step reached. */
    private static UserBadgeView badge(BadgeCatalog catalog, EarnedRow earned) {
        if (earned == null || catalog == null || catalog.view(earned.badgeId(), earned.month()) == null) {
            return null;
        }
        return new UserBadgeView(catalog.view(earned.badgeId(), earned.month()), true, earned.earnedAt(), earned.month(),
                new BadgeProgressView(1, 1));
    }

    // ---- the cursor ---------------------------------------------------------------------------

    private static String encode(long rank, Row row) {
        long micros = ChronoUnit.MICROS.between(Instant.EPOCH, row.changedAt());
        return new RankCursor(rank, row.points() + ":" + micros, row.userId().toString()).encode();
    }

    private static Cursor decode(String after) {
        RankCursor raw = RankCursor.decode(after);
        if (raw == null) {
            return null;
        }
        try {
            String[] parts = raw.key().split(":", -1);
            if (parts.length != 2) {
                throw new IllegalArgumentException("shape");
            }
            int points = Integer.parseInt(parts[0]);
            long micros = Long.parseLong(parts[1]);
            if (raw.rank() < 1 || raw.rank() > MAX_CURSOR_RANK || points < 0 || micros < 0 || micros > MAX_MICROS) {
                throw new IllegalArgumentException("range");
            }
            return new Cursor(raw.rank(), new Position(points, Instant.EPOCH.plus(micros, ChronoUnit.MICROS), raw.tieAsId()));
        } catch (IllegalArgumentException e) {
            throw new ValidationFailedException("after", "Cursor");
        }
    }
}
