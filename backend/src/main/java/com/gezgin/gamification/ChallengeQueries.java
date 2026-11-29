package com.gezgin.gamification;

import com.gezgin.checkin.CheckInAwards.ChallengeProgress;
import com.gezgin.common.config.GezginProperties;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.common.graphql.TimeIdCursor;
import com.gezgin.common.i18n.Language;
import com.gezgin.common.web.ClientRequest;
import com.gezgin.gamification.ChallengeRepository.Listed;
import com.gezgin.gamification.ChallengeRepository.UserRow;
import com.gezgin.gamification.GamificationViews.BadgeView;
import com.gezgin.gamification.GamificationViews.ChallengeConnectionView;
import com.gezgin.gamification.GamificationViews.ChallengeEdgeView;
import com.gezgin.gamification.GamificationViews.ChallengeSection;
import com.gezgin.gamification.GamificationViews.ChallengeStatus;
import com.gezgin.gamification.GamificationViews.ChallengeView;
import com.gezgin.place.PlaceDirectory;
import com.gezgin.place.PlaceViews.CategoryView;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * The reads of the challenge contract (API_CONTRACT section 10, D-074): the viewer's own challenges by section (BR-9.6), the
 * challenges named by a check-in result and by a notification. Everything is the viewer's own progress; there is no way to name
 * another user, so nothing of anyone else's can be reached. The answer time (status, remaining seconds) is the injected clock
 * (BR-1.8). These methods are deliberately not transactional: each statement is a read of its own, and a validation failure here
 * must not mark a caller's transaction rollback-only.
 */
@Service
class ChallengeQueries {

    static final int DEFAULT_PAGE_SIZE = 20;
    static final int MAX_PAGE_SIZE = 50;

    private final ChallengeRepository repository;
    private final BadgeQueries badges;
    private final PlaceDirectory places;
    private final GezginProperties properties;
    private final Clock clock;

    ChallengeQueries(ChallengeRepository repository, BadgeQueries badges, PlaceDirectory places,
            GezginProperties properties, Clock clock) {
        this.repository = repository;
        this.badges = badges;
        this.places = places;
        this.properties = properties;
        this.clock = clock;
    }

    private Language language() {
        return ClientRequest.preferredLanguage().orElse(properties.defaultLanguage());
    }

    // ---- the lists (BR-9.6) ----------------------------------------------------------------------

    /** One page of one section: ACTIVE soonest end first, COMPLETED most recent completion first, PAST most recent end first. */
    ChallengeConnectionView list(UUID viewerId, ChallengeSection section, Integer first, String after) {
        int size = first == null ? DEFAULT_PAGE_SIZE : first;
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationFailedException("first", "Range");
        }
        if (section == null) {
            throw new ValidationFailedException("section", "NotNull");
        }
        TimeIdCursor cursor = TimeIdCursor.decode(after);
        Instant afterTime = cursor == null ? null : cursor.time();
        UUID afterId = cursor == null ? null : cursor.id();
        Instant now = clock.instant();
        List<Listed> rows = switch (section) {
            case ACTIVE -> repository.active(viewerId, now, afterTime, afterId, size + 1);
            case COMPLETED -> repository.completed(viewerId, now, afterTime, afterId, size + 1);
            case PAST -> repository.past(viewerId, now, afterTime, afterId, size + 1);
        };
        boolean hasNext = rows.size() > size;
        List<Listed> page = hasNext ? rows.subList(0, size) : rows;

        Context context = new Context(language());
        List<ChallengeEdgeView> edges = new ArrayList<>();
        for (Listed listed : page) {
            Instant position = section == ChallengeSection.COMPLETED ? listed.row().completedAt()
                    : listed.challenge().endsAt();
            edges.add(new ChallengeEdgeView(TimeIdCursor.of(position, listed.challenge().id()).encode(),
                    view(listed.challenge(), listed.row(), now, context)));
        }
        String end = edges.isEmpty() ? null : edges.get(edges.size() - 1).cursor();
        return new ChallengeConnectionView(edges, new PageInfoView(hasNext && end != null, end));
    }

    // ---- what a check-in result and a notification name -------------------------------------------

    /** The challenges a check-in completed, in the order given, as they are now (COMPLETED, with the completion time). */
    List<ChallengeView> completed(UUID viewerId, List<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<UUID, ChallengeDefinition> definitions = repository.findAll(ids);
        Map<UUID, UserRow> rows = repository.userRows(viewerId, ids);
        Instant now = clock.instant();
        Context context = new Context(language());
        List<ChallengeView> views = new ArrayList<>();
        for (UUID id : ids) {
            ChallengeDefinition definition = definitions.get(id);
            if (definition != null) {
                views.add(view(definition, rows.get(id), now, context));
            }
        }
        return views;
    }

    /**
     * The active challenges whose progress a check-in changed, with the progress it had then: the snapshot of the result (a
     * replay shows the progress that was true at the time), so the status is ACTIVE and the completion time empty. A challenge
     * that the same check-in completed is listed in {@code completedIds} and left out here.
     */
    List<ChallengeView> progress(UUID viewerId, List<ChallengeProgress> progress, List<UUID> completedIds) {
        List<ChallengeProgress> open = progress.stream().filter(p -> !completedIds.contains(p.challengeId())).toList();
        if (open.isEmpty()) {
            return List.of();
        }
        Map<UUID, ChallengeDefinition> definitions = repository.findAll(open.stream().map(ChallengeProgress::challengeId).toList());
        Instant now = clock.instant();
        Context context = new Context(language());
        List<ChallengeView> views = new ArrayList<>();
        for (ChallengeProgress p : open) {
            ChallengeDefinition definition = definitions.get(p.challengeId());
            if (definition != null) {
                int target = definition.rule().target();
                UserRow snapshot = new UserRow(definition.id(), Math.max(0, Math.min(p.current(), target)), target, false, null);
                views.add(view(definition, snapshot, now, context, ChallengeStatus.ACTIVE));
            }
        }
        return views;
    }

    /** The challenge of a CHALLENGE_COMPLETED notification of the viewer, or null when it is gone. */
    ChallengeView forNotification(UUID viewerId, UUID challengeId) {
        List<ChallengeView> views = completed(viewerId, List.of(challengeId));
        return views.isEmpty() ? null : views.get(0);
    }

    /** The titles of the instances with these ids in the language of the request (the label of a point history row). */
    Map<UUID, String> titles(List<UUID> ids) {
        Language language = language();
        Map<UUID, String> titles = new java.util.HashMap<>();
        repository.findAll(ids).forEach((id, definition) -> titles.put(id, definition.title(language)));
        return titles;
    }

    // ---- the view ---------------------------------------------------------------------------------

    /** What building views of one request needs: the language, the badge catalog and the category names, each read when first used. */
    private final class Context {

        private final Language language;
        private BadgeCatalog catalog;
        private List<CategoryView> categories;

        Context(Language language) {
            this.language = language;
        }

        BadgeView badge(UUID id) {
            if (id == null) {
                return null;
            }
            if (catalog == null) {
                catalog = badges.catalog();
            }
            return catalog.view(id, null);
        }

        List<String> categoryNames(ChallengeRule rule) {
            if (rule.categories().isEmpty()) {
                return List.of();
            }
            if (categories == null) {
                categories = places.categories();
            }
            return rule.categories().stream()
                    .map(code -> categories.stream().filter(c -> c.code() == code).map(CategoryView::name).findFirst()
                            .orElse(code.name()))
                    .toList();
        }
    }

    private ChallengeView view(ChallengeDefinition challenge, UserRow row, Instant now, Context context) {
        ChallengeStatus status = row != null && row.completed() ? ChallengeStatus.COMPLETED
                : !challenge.endsAt().isAfter(now) ? ChallengeStatus.EXPIRED : ChallengeStatus.ACTIVE;
        return view(challenge, row, now, context, status);
    }

    private ChallengeView view(ChallengeDefinition challenge, UserRow row, Instant now, Context context,
            ChallengeStatus status) {
        ChallengeRule rule = challenge.rule();
        int target = rule.target();
        // BR-9.7: never above the target, never below 0; a completed challenge shows the target.
        int current = status == ChallengeStatus.COMPLETED ? target
                : Math.max(0, Math.min(row == null ? 0 : row.progress(), target));
        long millis = challenge.endsAt().toEpochMilli() - now.toEpochMilli();
        int remaining = millis <= 0 ? 0 : (int) Math.min(Integer.MAX_VALUE, (millis + 999) / 1000);
        Instant completedAt = status == ChallengeStatus.COMPLETED && row != null ? row.completedAt() : null;
        return new ChallengeView(challenge.id(), challenge.title(context.language), current, target, status,
                challenge.rewardPoints(), context.badge(challenge.rewardBadgeId()), challenge.endsAt(),
                ChallengeTexts.description(rule, context.language, context.categoryNames(rule)), rule.type(), rule.unit(),
                challenge.startsAt(), completedAt, remaining, challenge.periodKey());
    }
}
