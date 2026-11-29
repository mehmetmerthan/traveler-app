package com.gezgin.admin;

import com.gezgin.admin.AdminPaging.Edge;
import com.gezgin.checkin.CheckInModeration;
import com.gezgin.checkin.CheckInModeration.CheckInCounts;
import com.gezgin.common.admin.AdminChange;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.common.graphql.RankCursor;
import com.gezgin.common.settings.AdminSettings;
import com.gezgin.feed.CommentModeration;
import com.gezgin.gamification.BadgeAdmin;
import com.gezgin.gamification.ChallengeAdmin;
import com.gezgin.gamification.LeaderboardArchive;
import com.gezgin.gamification.LeaderboardArchive.ArchivePage;
import com.gezgin.gamification.LeaderboardArchive.ArchivedEntry;
import com.gezgin.gamification.LeaderboardArchive.ClosedMonth;
import com.gezgin.gamification.PointRuleAdmin;
import com.gezgin.identity.AccountAdmin;
import com.gezgin.moderation.ReportAdmin;
import com.gezgin.moderation.ReportTypes.ReportReason;
import com.gezgin.moderation.ReportTypes.ReportStatus;
import com.gezgin.moderation.ReportTypes.ReportTargetType;
import com.gezgin.place.PlaceAdmin;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admin use cases (BR-20.3, BR-20.4). The role check is not here: it is the one central rule of the GraphQL layer (every
 * root field named {@code admin...}, see {@code DenyByDefaultInstrumentation}). Each write is one transaction that changes the
 * data through the module that owns it and appends one audit row ({@link AuditLog}) with what changed, so a write and its
 * record commit or roll back together; reads are not audited. No rule lives here: the modules own them.
 */
@Service
public class AdminService {

    /** The longest window of the usage statistics. */
    static final int MAX_STATS_DAYS = 366;
    private static final int DEFAULT_STATS_DAYS = 30;

    private final AuditLog audit;
    private final AccountAdmin accounts;
    private final BadgeAdmin badges;
    private final ChallengeAdmin challenges;
    private final PointRuleAdmin pointRules;
    private final AdminSettings settings;
    private final PlaceAdmin places;
    private final ReportAdmin reports;
    private final CheckInModeration checkIns;
    private final CommentModeration comments;
    private final LeaderboardArchive archive;
    private final Clock clock;

    AdminService(AuditLog audit, AccountAdmin accounts, BadgeAdmin badges, ChallengeAdmin challenges,
            PointRuleAdmin pointRules, AdminSettings settings, PlaceAdmin places, ReportAdmin reports,
            CheckInModeration checkIns, CommentModeration comments, LeaderboardArchive archive, Clock clock) {
        this.audit = audit;
        this.accounts = accounts;
        this.badges = badges;
        this.challenges = challenges;
        this.pointRules = pointRules;
        this.settings = settings;
        this.places = places;
        this.reports = reports;
        this.checkIns = checkIns;
        this.comments = comments;
        this.archive = archive;
        this.clock = clock;
    }

    /** Appends the audit row of a write and returns what the API answers. */
    private <T> T recorded(UUID adminId, String action, String entityType, AdminChange<T> change) {
        audit.record(adminId, action, entityType, change);
        return change.result();
    }

    // ---- users --------------------------------------------------------------------------------------

    @Transactional
    public AccountAdmin.AdminUserRow suspendUser(UUID adminId, UUID userId) {
        return recorded(adminId, "USER_SUSPEND", "USER", accounts.suspend(userId));
    }

    @Transactional
    public AccountAdmin.AdminUserRow unsuspendUser(UUID adminId, UUID userId) {
        return recorded(adminId, "USER_UNSUSPEND", "USER", accounts.unsuspend(userId));
    }

    // ---- badges and challenges ----------------------------------------------------------------------

    @Transactional
    public BadgeAdmin.BadgeRow createBadge(UUID adminId, BadgeAdmin.CreateInput input) {
        return recorded(adminId, "BADGE_CREATE", "BADGE", badges.create(input));
    }

    @Transactional
    public BadgeAdmin.BadgeRow updateBadge(UUID adminId, BadgeAdmin.UpdateInput input) {
        return recorded(adminId, "BADGE_UPDATE", "BADGE", badges.update(input));
    }

    @Transactional
    public ChallengeAdmin.TemplateRow createChallengeTemplate(UUID adminId, ChallengeAdmin.CreateTemplateInput input) {
        return recorded(adminId, "CHALLENGE_TEMPLATE_CREATE", "CHALLENGE_TEMPLATE", challenges.createTemplate(input));
    }

    @Transactional
    public ChallengeAdmin.TemplateRow updateChallengeTemplate(UUID adminId, ChallengeAdmin.UpdateTemplateInput input) {
        return recorded(adminId, "CHALLENGE_TEMPLATE_UPDATE", "CHALLENGE_TEMPLATE", challenges.updateTemplate(input));
    }

    @Transactional
    public ChallengeAdmin.InstanceRow createChallenge(UUID adminId, ChallengeAdmin.CreateInstanceInput input) {
        return recorded(adminId, "CHALLENGE_CREATE", "CHALLENGE", challenges.createInstance(input));
    }

    // ---- point rules, configuration, places, categories -----------------------------------------------

    @Transactional
    public PointRuleAdmin.RuleRow updatePointRule(UUID adminId, PointRuleAdmin.RuleRow input) {
        return recorded(adminId, "POINT_RULE_UPDATE", "POINT_RULE", pointRules.update(input.code(), input.amount()));
    }

    @Transactional
    public AdminSettings.Entry updateConfig(UUID adminId, String key, String value) {
        return recorded(adminId, "CONFIG_UPDATE", "CONFIG", settings.update(key, value, adminId));
    }

    @Transactional
    public PlaceAdmin.PlaceRowView updatePlace(UUID adminId, PlaceAdmin.UpdatePlaceInput input) {
        return recorded(adminId, "PLACE_UPDATE", "PLACE", places.update(input));
    }

    @Transactional
    public PlaceAdmin.CategoryRowView updatePlaceCategory(UUID adminId, PlaceAdmin.UpdateCategoryInput input) {
        return recorded(adminId, "CATEGORY_UPDATE", "PLACE_CATEGORY", places.updateCategory(input));
    }

    // ---- reports and moderation -----------------------------------------------------------------------

    @Transactional
    public ReportAdmin.ReportRow resolveReport(UUID adminId, UUID reportId, ReportStatus status, String note,
            boolean resolveSameTarget) {
        return recorded(adminId, "REPORT_RESOLVE", "REPORT", reports.resolve(reportId, status, note, resolveSameTarget, adminId));
    }

    /** The outcome of {@link #removeContent}. */
    public record RemoveContentPayload(boolean removed, int resolvedReports) {}

    /**
     * Removes a check-in, a comment or a photo through the same operation the owner's delete runs, with the reason in the audit row.
     * With {@code resolveOpenReports} the open reports on the target are resolved as ACTIONED in the same transaction.
     */
    @Transactional
    public RemoveContentPayload removeContent(UUID adminId, ReportTargetType type, UUID targetId, ReportReason reason,
            boolean resolveOpenReports) {
        if (type == null || type == ReportTargetType.USER) {
            throw new ValidationFailedException("targetType", "NotAllowed");
        }
        if (targetId == null) {
            throw new ValidationFailedException("targetId", "NotNull");
        }
        if (reason == null) {
            throw new ValidationFailedException("reason", "NotNull");
        }
        boolean removed = switch (type) {
            case CHECKIN -> checkIns.removeCheckIn(targetId);
            case PHOTO -> checkIns.removePhoto(targetId);
            case COMMENT -> comments.removeComment(targetId);
            case USER -> throw new IllegalStateException("handled above");
        };
        int resolved = resolveOpenReports ? reports.resolveOpenOn(type, targetId, ReportStatus.ACTIONED, null, adminId,
                clock.instant().truncatedTo(ChronoUnit.MICROS)) : 0;
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("removed", false);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("removed", removed);
        after.put("reason", reason.name());
        after.put("resolvedReports", resolved);
        RemoveContentPayload payload = new RemoveContentPayload(removed, resolved);
        return recorded(adminId, "CONTENT_REMOVE", type.name(), new AdminChange<>(targetId, null, before, after, payload));
    }

    // ---- reads that are not plain pass-throughs ---------------------------------------------------------

    /** The frozen ranking of a closed month as a connection whose cursor is the rank (ADM-7). */
    public record ArchiveConnection(ClosedMonth month, List<Edge<ArchivedEntry>> edges, PageInfoView pageInfo) {}

    @Transactional(readOnly = true)
    public ArchiveConnection monthlyLeaderboard(String month, Integer first, String after) {
        RankCursor cursor = RankCursor.decode(after);
        ArchivePage page = archive.ranking(month, first, cursor == null ? 0 : (int) Math.min(cursor.rank(), Integer.MAX_VALUE))
                .orElseThrow(() -> new NotFoundException("No such closed month"));
        List<Edge<ArchivedEntry>> edges = page.entries().stream()
                .map(entry -> new Edge<>(new RankCursor(entry.rank(), "", "").encode(), entry)).toList();
        return new ArchiveConnection(page.month(), edges,
                new PageInfoView(page.hasNext(), edges.isEmpty() ? null : edges.get(edges.size() - 1).cursor()));
    }

    /** {@code AdminUserStats}. */
    public record UserStats(long total, long verified, long suspended, long newInPeriod) {}

    /** {@code AdminCheckInStats}. */
    public record CheckInStats(long total, long inPeriod) {}

    /** {@code AdminUsageStats}. */
    public record UsageStats(Instant from, Instant to, UserStats users, CheckInStats checkIns, long activeUsers) {}

    /**
     * Usage statistics for {@code [from, to)} (ADM-8), computed on demand by indexed statements: account counts, check-in counts and
     * the accounts active in the window (a session started or refreshed, or an existing check-in created, counted once).
     */
    @Transactional(readOnly = true)
    public UsageStats usage(Instant from, Instant to) {
        Instant end = to == null ? clock.instant().truncatedTo(ChronoUnit.MICROS) : to;
        Instant start = from == null ? end.minus(Duration.ofDays(DEFAULT_STATS_DAYS)) : from;
        if (!start.isBefore(end)) {
            throw new ValidationFailedException("to", "Window");
        }
        if (end.isAfter(start.plus(Duration.ofDays(MAX_STATS_DAYS)))) {
            throw new ValidationFailedException("from", "Window");
        }
        AccountAdmin.AccountCounts users = accounts.counts(start, end);
        CheckInCounts counts = checkIns.counts(start, end);
        return new UsageStats(start, end, new UserStats(users.total(), users.verified(), users.suspended(), users.newInPeriod()),
                new CheckInStats(counts.total(), counts.inPeriod()), accounts.activeUsers(start, end));
    }
}
