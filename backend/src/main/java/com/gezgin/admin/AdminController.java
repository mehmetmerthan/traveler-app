package com.gezgin.admin;

import com.gezgin.admin.AdminPaging.Connection;
import com.gezgin.checkin.CheckInModeration;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.security.CurrentUser;
import com.gezgin.common.settings.AdminSettings;
import com.gezgin.gamification.BadgeAdmin;
import com.gezgin.gamification.ChallengeAdmin;
import com.gezgin.gamification.LeaderboardArchive;
import com.gezgin.gamification.PointRuleAdmin;
import com.gezgin.identity.AccountAdmin;
import com.gezgin.moderation.ReportAdmin;
import com.gezgin.moderation.ReportTypes.ReportReason;
import com.gezgin.moderation.ReportTypes.ReportStatus;
import com.gezgin.moderation.ReportTypes.ReportTargetType;
import com.gezgin.place.PlaceAdmin;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * The resolvers of the admin API (API_CONTRACT section 10, "Admin"; schema file {@code admin.graphqls}). Thin by design: the role
 * is checked before any of them runs, by the one rule of the GraphQL layer for every root field starting with {@code admin}; the
 * rules live in the modules that own the data and the audit row in {@link AdminService}. None of these methods is public (no
 * {@code @PublicOperation}), and an admin field could not be made public anyway.
 */
@Controller
class AdminController {

    // ---- inputs that only this controller knows -------------------------------------------------------

    record SuspendUserInput(UUID userId) {}

    record UpdatePointRuleInput(com.gezgin.checkin.PointReason code, Integer amount) {}

    record UpdateConfigInput(String key, String value) {}

    record ResolveReportInput(UUID reportId, ReportStatus status, String note, Boolean resolveSameTarget) {}

    record RemoveContentInput(ReportTargetType targetType, UUID targetId, ReportReason reason, Boolean resolveOpenReports) {}

    private final AdminService service;
    private final AuditLog audit;
    private final AccountAdmin accounts;
    private final BadgeAdmin badges;
    private final ChallengeAdmin challenges;
    private final PointRuleAdmin pointRules;
    private final AdminSettings settings;
    private final PlaceAdmin places;
    private final ReportAdmin reports;
    private final CheckInModeration checkIns;
    private final LeaderboardArchive archive;

    AdminController(AdminService service, AuditLog audit, AccountAdmin accounts, BadgeAdmin badges,
            ChallengeAdmin challenges, PointRuleAdmin pointRules, AdminSettings settings, PlaceAdmin places,
            ReportAdmin reports, CheckInModeration checkIns, LeaderboardArchive archive) {
        this.service = service;
        this.audit = audit;
        this.accounts = accounts;
        this.badges = badges;
        this.challenges = challenges;
        this.pointRules = pointRules;
        this.settings = settings;
        this.places = places;
        this.reports = reports;
        this.checkIns = checkIns;
        this.archive = archive;
    }

    private static UUID admin() {
        return CurrentUser.require().userId();
    }

    private static UUID id(String raw, String field) {
        try {
            return raw == null ? null : UUID.fromString(raw.strip());
        } catch (IllegalArgumentException e) {
            throw new ValidationFailedException(field, "Format");
        }
    }

    // ---- reads ----------------------------------------------------------------------------------------

    @QueryMapping
    Connection<AccountAdmin.AdminUserRow> adminUsers(@Argument String search, @Argument Boolean suspended,
            @Argument Boolean unverified, @Argument Integer first, @Argument String after) {
        int size = AdminPaging.size(first);
        AccountAdmin.UserPage page = accounts.list(search, suspended, unverified, AdminPaging.cursor(after), size);
        return AdminPaging.connection(page.rows(), page.hasNext(), AccountAdmin.AdminUserRow::createdAt,
                AccountAdmin.AdminUserRow::id, row -> row);
    }

    @QueryMapping
    List<BadgeAdmin.BadgeRow> adminBadges() {
        return badges.list();
    }

    @QueryMapping
    List<ChallengeAdmin.TemplateRow> adminChallengeTemplates() {
        return challenges.templates();
    }

    @QueryMapping
    Connection<ChallengeAdmin.InstanceRow> adminChallenges(@Argument String templateId, @Argument Integer first,
            @Argument String after) {
        int size = AdminPaging.size(first);
        ChallengeAdmin.InstancePage page = challenges.instances(id(templateId, "templateId"), AdminPaging.cursor(after), size);
        return AdminPaging.connection(page.rows(), page.hasNext(), ChallengeAdmin.InstanceRow::startsAt,
                ChallengeAdmin.InstanceRow::id, row -> row);
    }

    @QueryMapping
    List<PointRuleAdmin.RuleRow> adminPointRules() {
        return pointRules.list();
    }

    @QueryMapping
    List<AdminSettings.Entry> adminConfig() {
        return settings.list();
    }

    @QueryMapping
    Connection<PlaceAdmin.PlaceRowView> adminPlaces(@Argument String search, @Argument Boolean active,
            @Argument Integer first, @Argument String after) {
        int size = AdminPaging.size(first);
        PlaceAdmin.PlacePage page = places.list(search, active, AdminPaging.cursor(after), size);
        return AdminPaging.connection(page.rows(), page.hasNext(), PlaceAdmin.PlaceRowView::createdAt,
                PlaceAdmin.PlaceRowView::id, row -> row);
    }

    @QueryMapping
    List<PlaceAdmin.CategoryRowView> adminPlaceCategories() {
        return places.categories();
    }

    @QueryMapping
    Connection<ReportAdmin.ReportRow> adminReports(@Argument ReportStatus status, @Argument ReportTargetType targetType,
            @Argument Integer first, @Argument String after) {
        int size = AdminPaging.size(first);
        ReportAdmin.ReportPage page = reports.list(status == null ? ReportStatus.OPEN : status, targetType,
                AdminPaging.cursor(after), size);
        return AdminPaging.connection(page.rows(), page.hasNext(), ReportAdmin.ReportRow::createdAt,
                ReportAdmin.ReportRow::id, row -> row);
    }

    @QueryMapping
    Connection<CheckInModeration.FlaggedCheckIn> adminFlaggedCheckIns(@Argument Integer first, @Argument String after) {
        int size = AdminPaging.size(first);
        CheckInModeration.FlaggedPage page = checkIns.flagged(AdminPaging.cursor(after), size);
        return AdminPaging.connection(page.rows(), page.hasNext(), CheckInModeration.FlaggedCheckIn::createdAt,
                CheckInModeration.FlaggedCheckIn::id, row -> row);
    }

    @QueryMapping
    List<LeaderboardArchive.ClosedMonth> adminClosedMonths() {
        return archive.closedMonths();
    }

    @QueryMapping
    AdminService.ArchiveConnection adminMonthlyLeaderboard(@Argument String month, @Argument Integer first,
            @Argument String after) {
        return service.monthlyLeaderboard(month, first, after);
    }

    @QueryMapping
    AdminService.UsageStats adminUsageStats(@Argument Instant from, @Argument Instant to) {
        return service.usage(from, to);
    }

    @QueryMapping
    Connection<ReportAdmin.FeedbackRow> adminFeedback(@Argument Integer first, @Argument String after) {
        int size = AdminPaging.size(first);
        ReportAdmin.FeedbackPage page = reports.feedback(AdminPaging.cursor(after), size);
        return AdminPaging.connection(page.rows(), page.hasNext(), ReportAdmin.FeedbackRow::createdAt,
                ReportAdmin.FeedbackRow::id, row -> row);
    }

    @QueryMapping
    Connection<AuditLog.Entry> adminAuditLog(@Argument String entityType, @Argument String action,
            @Argument String adminId, @Argument Integer first, @Argument String after) {
        int size = AdminPaging.size(first);
        AuditLog.EntryPage page = audit.list(entityType, action, id(adminId, "adminId"), AdminPaging.cursor(after), size);
        return AdminPaging.connection(page.rows(), page.hasNext(), AuditLog.Entry::createdAt, AuditLog.Entry::id, row -> row);
    }

    // ---- writes (each appends one audit row) ------------------------------------------------------------

    @MutationMapping
    AccountAdmin.AdminUserRow adminSuspendUser(@Argument SuspendUserInput input) {
        return service.suspendUser(admin(), required(input == null ? null : input.userId(), "userId"));
    }

    @MutationMapping
    AccountAdmin.AdminUserRow adminUnsuspendUser(@Argument SuspendUserInput input) {
        return service.unsuspendUser(admin(), required(input == null ? null : input.userId(), "userId"));
    }

    @MutationMapping
    BadgeAdmin.BadgeRow adminCreateBadge(@Argument BadgeAdmin.CreateInput input) {
        return service.createBadge(admin(), input);
    }

    @MutationMapping
    BadgeAdmin.BadgeRow adminUpdateBadge(@Argument BadgeAdmin.UpdateInput input) {
        return service.updateBadge(admin(), input);
    }

    @MutationMapping
    ChallengeAdmin.TemplateRow adminCreateChallengeTemplate(@Argument ChallengeAdmin.CreateTemplateInput input) {
        return service.createChallengeTemplate(admin(), input);
    }

    @MutationMapping
    ChallengeAdmin.TemplateRow adminUpdateChallengeTemplate(@Argument ChallengeAdmin.UpdateTemplateInput input) {
        return service.updateChallengeTemplate(admin(), input);
    }

    @MutationMapping
    ChallengeAdmin.InstanceRow adminCreateChallenge(@Argument ChallengeAdmin.CreateInstanceInput input) {
        return service.createChallenge(admin(), input);
    }

    @MutationMapping
    PointRuleAdmin.RuleRow adminUpdatePointRule(@Argument UpdatePointRuleInput input) {
        return service.updatePointRule(admin(), new PointRuleAdmin.RuleRow(input.code(), input.amount() == null ? -1 : input.amount()));
    }

    @MutationMapping
    AdminSettings.Entry adminUpdateConfig(@Argument UpdateConfigInput input) {
        return service.updateConfig(admin(), input.key() == null ? "" : input.key().strip(), input.value());
    }

    @MutationMapping
    PlaceAdmin.PlaceRowView adminUpdatePlace(@Argument PlaceAdmin.UpdatePlaceInput input) {
        return service.updatePlace(admin(), input);
    }

    @MutationMapping
    PlaceAdmin.CategoryRowView adminUpdatePlaceCategory(@Argument PlaceAdmin.UpdateCategoryInput input) {
        return service.updatePlaceCategory(admin(), input);
    }

    @MutationMapping
    ReportAdmin.ReportRow adminResolveReport(@Argument ResolveReportInput input) {
        return service.resolveReport(admin(), required(input.reportId(), "reportId"), input.status(), input.note(),
                Boolean.TRUE.equals(input.resolveSameTarget()));
    }

    @MutationMapping
    AdminService.RemoveContentPayload adminRemoveContent(@Argument RemoveContentInput input) {
        return service.removeContent(admin(), input.targetType(), input.targetId(), input.reason(),
                Boolean.TRUE.equals(input.resolveOpenReports()));
    }

    private static UUID required(UUID value, String field) {
        if (value == null) {
            throw new ValidationFailedException(field, "NotNull");
        }
        return value;
    }
}
