package com.gezgin.gamification;

import com.gezgin.common.admin.AdminChange;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.checkin.PointReason;
import com.gezgin.common.error.ValidationFailedException.FieldViolation;
import com.gezgin.gamification.GamificationViews.BadgeGroup;
import com.gezgin.gamification.GamificationViews.BadgeRuleType;
import com.gezgin.gamification.GamificationViews.BadgeTier;
import com.gezgin.place.PlaceCategoryCode;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * The admin face of badge definitions (BR-20.3, ADM-2, ADM-9). A definition is a row ({@code badge}); the engine reads the rows on
 * every evaluation and keeps no copy, so a badge created or changed here is effective for the next check-in of the running
 * application, with nothing to redeploy or reset (BR-7.1).
 *
 * <p>The rule is validated by {@link BadgeRule#parse}, the parser the engine itself uses, so a definition that this class accepts is
 * one the engine reads (the engine ignores and logs a row it cannot read). Earned badges are never revoked (BR-7.5, BR-6.5): a
 * changed rule or a deactivation applies from the next evaluation. What the counters do when a badge leaves or joins the active
 * collection is decided in {@link #update}. The zone of a landmark badge lives only in its {@code LANDMARK_ZONE} parameters;
 * {@code Place.grantsBadge} and the explore lists derive it from there (D-080), so there is no second copy to keep in step.
 * The caller (the admin module) checks the role and writes the audit row.
 */
@Service
public class BadgeAdmin {

    /** The parameters of a rule; the keys are those of {@code badge.rule_params} (DATA_MODEL section 10). */
    public record RuleParams(Double lat, Double lng, Integer radiusMeters, String countryCode, String provinceCode,
            String adminArea, Integer n, Integer fromHour, Integer toHour, List<PlaceCategoryCode> categories, Integer rank) {}

    /** A rule: the type and its parameters. */
    public record RuleInput(BadgeRuleType type, RuleParams params) {}

    /** {@code AdminCreateBadgeInput}. */
    public record CreateInput(String code, BadgeGroup group, BadgeTier tier, RuleInput rule, Integer rewardPoints,
            String artworkKey, Boolean inCollection, Boolean active, Integer sortOrder, String nameTr, String nameEn,
            String descriptionTr, String descriptionEn) {}

    /**
     * {@code AdminUpdateBadgeInput}: a null field stays as it is; {@code useTierReward} true clears the reward override so the
     * tier default applies again.
     */
    public record UpdateInput(UUID id, BadgeTier tier, RuleInput rule, Integer rewardPoints, Boolean useTierReward,
            String artworkKey, Boolean inCollection, Boolean active, String nameTr, String nameEn, String descriptionTr,
            String descriptionEn) {}

    /** A badge as the admin API shows it. */
    public record BadgeRow(UUID id, String code, BadgeGroup group, BadgeTier tier, BadgeRuleType ruleType,
            RuleParams rule, Integer rewardPoints, int effectiveRewardPoints, String artworkKey, boolean inCollection,
            boolean active, int sortOrder, String nameTr, String nameEn, String descriptionTr, String descriptionEn,
            long earnedCount) {}

    static final Pattern CODE = Pattern.compile("^[A-Z][A-Z0-9_]{2,39}$");
    static final Pattern ARTWORK = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
    private static final int MAX_REWARD = 100_000;
    private static final int MAX_SORT_ORDER = 100_000;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final BadgeRepository repository;
    private final PointRules pointRules;
    private final Clock clock;

    BadgeAdmin(BadgeRepository repository, PointRules pointRules, Clock clock) {
        this.repository = repository;
        this.pointRules = pointRules;
        this.clock = clock;
    }

    /** Every badge, active or not, in catalog order. */
    @Transactional(readOnly = true)
    public List<BadgeRow> list() {
        Map<UUID, Long> counts = repository.earnedCounts();
        Map<PointReason, Integer> tiers = pointRules.all();
        return repository.all().stream().map(badge -> row(badge, counts.getOrDefault(badge.id(), 0L), tiers)).toList();
    }

    /**
     * Creates an ordinary badge (landmark, city or achievement group; the monthly winner badges are seeded and fixed).
     *
     * @throws ValidationFailedException with the offending fields: a malformed code, a duplicate code or position, a rule the
     *     engine's parser rejects, a rule that does not fit the group, a malformed artwork key, texts out of bounds
     */
    @Transactional
    public AdminChange<BadgeRow> create(CreateInput input) {
        List<FieldViolation> violations = new ArrayList<>();
        String code = input.code() == null ? "" : input.code().strip();
        if (!CODE.matcher(code).matches()) {
            violations.add(new FieldViolation("code", "Format"));
        }
        BadgeGroup group = input.group();
        if (group == null || group == BadgeGroup.MONTHLY) {
            violations.add(new FieldViolation("group", "NotAllowed"));
        }
        BadgeTier tier = input.tier() == null ? BadgeTier.STANDARD : input.tier();
        RuleSpec rule = rule(input.rule(), group, violations);
        Integer reward = reward(input.rewardPoints(), violations);
        String artwork = artwork(input.artworkKey(), code, violations);
        String nameTr = text(input.nameTr(), "nameTr", 120, violations);
        String nameEn = text(input.nameEn(), "nameEn", 120, violations);
        String descriptionTr = text(input.descriptionTr(), "descriptionTr", 400, violations);
        String descriptionEn = text(input.descriptionEn(), "descriptionEn", 400, violations);
        if (input.sortOrder() != null && (input.sortOrder() < 1 || input.sortOrder() > MAX_SORT_ORDER)) {
            violations.add(new FieldViolation("sortOrder", "Range"));
        }
        if (!violations.isEmpty()) {
            throw new ValidationFailedException(violations);
        }
        repository.lockCatalogOrder();
        if (repository.codeExists(code)) {
            throw new ValidationFailedException("code", "Taken");
        }
        int sortOrder = input.sortOrder() == null ? repository.nextSortOrder() : input.sortOrder();
        if (repository.sortOrderExists(sortOrder)) {
            throw new ValidationFailedException("sortOrder", "Taken");
        }
        boolean inCollection = input.inCollection() == null || input.inCollection();
        boolean active = input.active() == null || input.active();
        UUID id = UUID.randomUUID();
        repository.insertDefinition(id, code, group, tier, rule.type(), rule.json(), reward, artwork, inCollection, active,
                sortOrder, nameTr, nameEn, descriptionTr, descriptionEn, clock.instant().truncatedTo(ChronoUnit.MICROS));
        BadgeRow created = row(id);
        return AdminChange.create(id, null, snapshot(created), created);
    }

    /**
     * Changes a badge. Earned badges stay earned (BR-7.5, BR-6.5); a changed rule applies from the next evaluation.
     *
     * <p><b>Counters (decision of P6-01).</b> {@code user_stats.badge_count} counts the ordinary badges of the <em>active
     * collection</em> that the user holds, which is what {@code earnedCount} next to {@code totalCount} shows. When an update
     * takes a badge out of that set (deactivation, or leaving the collection) the counter of every holder drops by one in the
     * same transaction, and when it brings the badge back (reactivation) it rises by one. The earned rows are never touched, so
     * a reactivated badge is still held, and nothing is awarded or revoked.
     *
     * @throws NotFoundException for an unknown badge
     * @throws ValidationFailedException for invalid fields (see {@link #create})
     */
    @Transactional
    public AdminChange<BadgeRow> update(UpdateInput input) {
        // One admin badge write at a time: with the catalog lock first, no two administrators can hold two badge rows and wait for
        // each other's holders' statistics rows through the check-ins of those holders (DATA_MODEL, "Lock order").
        repository.lockCatalogOrder();
        BadgeDefinition current = repository.lockForUpdate(input.id() == null ? new UUID(0, 0) : input.id())
                .orElseThrow(() -> new NotFoundException("No such badge"));
        List<FieldViolation> violations = new ArrayList<>();
        BadgeTier tier = input.tier() == null ? current.tier() : input.tier();
        RuleSpec rule = null;
        if (input.rule() != null) {
            if (current.group() == BadgeGroup.MONTHLY) {
                violations.add(new FieldViolation("rule", "NotAllowed"));
            } else {
                rule = rule(input.rule(), current.group(), violations);
            }
        }
        Integer reward = current.rewardPoints();
        if (Boolean.TRUE.equals(input.useTierReward())) {
            if (input.rewardPoints() != null) {
                violations.add(new FieldViolation("rewardPoints", "Conflict"));
            }
            reward = null;
        } else if (input.rewardPoints() != null) {
            reward = reward(input.rewardPoints(), violations);
        }
        String artwork = input.artworkKey() == null ? current.artworkKey() : artwork(input.artworkKey(), null, violations);
        boolean inCollection = input.inCollection() == null ? current.inCollection() : input.inCollection();
        if (current.group() == BadgeGroup.MONTHLY && inCollection) {
            violations.add(new FieldViolation("inCollection", "NotAllowed"));
        }
        boolean active = input.active() == null ? current.active() : input.active();
        String nameTr = input.nameTr() == null ? current.nameTr() : text(input.nameTr(), "nameTr", 120, violations);
        String nameEn = input.nameEn() == null ? current.nameEn() : text(input.nameEn(), "nameEn", 120, violations);
        String descriptionTr = input.descriptionTr() == null ? current.descriptionTr()
                : text(input.descriptionTr(), "descriptionTr", 400, violations);
        String descriptionEn = input.descriptionEn() == null ? current.descriptionEn()
                : text(input.descriptionEn(), "descriptionEn", 400, violations);
        if (!violations.isEmpty()) {
            throw new ValidationFailedException(violations);
        }

        BadgeRow before = row(current.id());
        BadgeRuleType type = rule == null ? current.rule().type() : rule.type();
        String params = rule == null ? currentParams(current) : rule.json();
        boolean countedBefore = counted(current.group(), current.inCollection(), current.active());
        boolean countedAfter = counted(current.group(), inCollection, active);
        repository.updateDefinition(current.id(), tier, type, params, reward, artwork, inCollection, active, nameTr, nameEn,
                descriptionTr, descriptionEn);
        if (countedBefore != countedAfter) {
            repository.adjustHolderCounts(current.id(), countedAfter ? 1 : -1);
        }
        BadgeRow after = row(current.id());
        return AdminChange.update(current.id(), null, snapshot(before), snapshot(after), after);
    }

    /** Whether holders of the badge count it in {@code user_stats.badge_count}. */
    private static boolean counted(BadgeGroup group, boolean inCollection, boolean active) {
        return group != BadgeGroup.MONTHLY && inCollection && active;
    }

    private BadgeRow row(UUID id) {
        BadgeDefinition badge = repository.find(id).orElseThrow(() -> new IllegalStateException("badge vanished"));
        long count = repository.earnedCounts().getOrDefault(id, 0L);
        return row(badge, count, pointRules.all());
    }

    private static BadgeRow row(BadgeDefinition badge, long earned, Map<PointReason, Integer> tiers) {
        BadgeRule rule = badge.rule();
        RuleParams params = new RuleParams(rule.latitude(), rule.longitude(), rule.radiusMeters(), rule.countryCode(),
                rule.provinceCode(), rule.adminArea(), rule.count(), rule.fromHour(), rule.toHour(),
                rule.categories().isEmpty() ? null : rule.categories(), rule.rank());
        return new BadgeRow(badge.id(), badge.code(), badge.group(), badge.tier(), rule.type(), params,
                badge.rewardPoints(), badge.reward(reason -> tiers.getOrDefault(reason, 0)), badge.artworkKey(),
                badge.inCollection(), badge.active(), badge.sortOrder(), badge.nameTr(), badge.nameEn(),
                badge.descriptionTr(), badge.descriptionEn(), earned);
    }

    /** The audit snapshot of a badge: ids and settings, no person (badge texts are catalog text). */
    private static Map<String, Object> snapshot(BadgeRow row) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("code", row.code());
        snapshot.put("group", row.group().name());
        snapshot.put("tier", row.tier().name());
        snapshot.put("ruleType", row.ruleType().name());
        snapshot.put("rule", ruleMap(row.rule()));
        snapshot.put("rewardPoints", row.rewardPoints());
        snapshot.put("artworkKey", row.artworkKey());
        snapshot.put("inCollection", row.inCollection());
        snapshot.put("active", row.active());
        snapshot.put("sortOrder", row.sortOrder());
        snapshot.put("nameTr", row.nameTr());
        snapshot.put("nameEn", row.nameEn());
        snapshot.put("descriptionTr", row.descriptionTr());
        snapshot.put("descriptionEn", row.descriptionEn());
        return snapshot;
    }

    private static Map<String, Object> ruleMap(RuleParams p) {
        Map<String, Object> map = new LinkedHashMap<>();
        put(map, "lat", p.lat());
        put(map, "lng", p.lng());
        put(map, "radiusMeters", p.radiusMeters());
        put(map, "countryCode", p.countryCode());
        put(map, "provinceCode", p.provinceCode());
        put(map, "adminArea", p.adminArea());
        put(map, "n", p.n());
        put(map, "fromHour", p.fromHour());
        put(map, "toHour", p.toHour());
        put(map, "categories", p.categories() == null ? null : p.categories().stream().map(Enum::name).toList());
        put(map, "rank", p.rank());
        return map;
    }

    private static void put(Map<String, Object> map, String key, Object value) {
        if (value != null) {
            map.put(key, value);
        }
    }

    // ---- validation -----------------------------------------------------------------------------

    /** A validated rule: the type and the JSON that is stored. */
    private record RuleSpec(BadgeRuleType type, String json) {}

    /** The parameter keys a rule type reads (anything else given is refused, so a typo or a leftover cannot hide). */
    private static final Map<BadgeRuleType, Set<String>> KEYS = Map.ofEntries(
            Map.entry(BadgeRuleType.LANDMARK_ZONE, Set.of("lat", "lng", "radiusMeters")),
            Map.entry(BadgeRuleType.CITY_VISIT, Set.of("countryCode", "provinceCode", "adminArea")),
            Map.entry(BadgeRuleType.FIRST_CHECKIN, Set.of()),
            Map.entry(BadgeRuleType.ALL_TR_PROVINCES, Set.of()),
            Map.entry(BadgeRuleType.DISTINCT_PLACES, Set.of("n")),
            Map.entry(BadgeRuleType.DISTINCT_CITIES, Set.of("n")),
            Map.entry(BadgeRuleType.DISTINCT_COUNTRIES, Set.of("n")),
            Map.entry(BadgeRuleType.PHOTO_CHECKINS, Set.of("n")),
            Map.entry(BadgeRuleType.NIGHT_CHECKINS, Set.of("n", "fromHour", "toHour")),
            Map.entry(BadgeRuleType.CATEGORY_DISTINCT_PLACES, Set.of("n", "categories")),
            Map.entry(BadgeRuleType.MONTHLY_RANK, Set.of("rank")));

    private static RuleSpec rule(RuleInput input, BadgeGroup group, List<FieldViolation> violations) {
        if (input == null || input.type() == null) {
            violations.add(new FieldViolation("rule", "NotNull"));
            return null;
        }
        BadgeRuleType type = input.type();
        boolean fits = switch (group == null ? BadgeGroup.ACHIEVEMENT : group) {
            case LANDMARK -> type == BadgeRuleType.LANDMARK_ZONE;
            case CITY -> type == BadgeRuleType.CITY_VISIT;
            case ACHIEVEMENT -> type != BadgeRuleType.LANDMARK_ZONE && type != BadgeRuleType.CITY_VISIT
                    && type != BadgeRuleType.MONTHLY_RANK;
            case MONTHLY -> false;
        };
        if (!fits) {
            violations.add(new FieldViolation("rule.type", "NotAllowed"));
            return null;
        }
        RuleParams p = input.params() == null ? new RuleParams(null, null, null, null, null, null, null, null, null, null, null)
                : input.params();
        Map<String, Object> given = ruleMap(p);
        Set<String> allowed = KEYS.get(type);
        boolean extra = false;
        for (String key : given.keySet()) {
            if (!allowed.contains(key)) {
                violations.add(new FieldViolation("rule.params." + key, "NotUsed"));
                extra = true;
            }
        }
        if (extra) {
            return null;
        }
        if (given.containsKey("countryCode")) {
            given.put("countryCode", String.valueOf(given.get("countryCode")).strip().toUpperCase(Locale.ROOT));
        }
        String json = JSON.writeValueAsString(given);
        try {
            BadgeRule.parse(type, json);
        } catch (IllegalArgumentException e) {
            violations.add(new FieldViolation("rule.params." + offendingKey(e.getMessage()), "Invalid"));
            return null;
        }
        return new RuleSpec(type, json);
    }

    /** The key a parser message names: {@code "rule_params of T: n is missing or invalid"} gives {@code n}; the first word. */
    static String offendingKey(String message) {
        if (message != null) {
            int colon = message.indexOf(": ");
            int end = message.indexOf(" is ", colon + 2);
            if (colon >= 0 && end > colon) {
                return message.substring(colon + 2, end).split(" ")[0];
            }
        }
        return "params";
    }

    private static Integer reward(Integer value, List<FieldViolation> violations) {
        if (value != null && (value < 0 || value > MAX_REWARD)) {
            violations.add(new FieldViolation("rewardPoints", "Range"));
        }
        return value;
    }

    private static String artwork(String given, String code, List<FieldViolation> violations) {
        String key = given == null ? (code == null ? "" : code.toLowerCase(Locale.ROOT).replace('_', '-')) : given.strip();
        if (key.length() > 60 || !ARTWORK.matcher(key).matches()) {
            violations.add(new FieldViolation("artworkKey", "Format"));
        }
        return key;
    }

    private static String text(String value, String field, int max, List<FieldViolation> violations) {
        String text = value == null ? "" : value.strip();
        if (text.isEmpty()) {
            violations.add(new FieldViolation(field, "NotBlank"));
        } else if (text.codePointCount(0, text.length()) > max) {
            violations.add(new FieldViolation(field, "Size"));
        }
        return text;
    }

    /** The stored parameters of a definition as JSON, rebuilt from the parsed rule (only the keys of its type). */
    private static String currentParams(BadgeDefinition badge) {
        BadgeRule rule = badge.rule();
        RuleParams p = new RuleParams(rule.latitude(), rule.longitude(), rule.radiusMeters(), rule.countryCode(),
                rule.provinceCode(), rule.adminArea(), rule.count(), rule.fromHour(), rule.toHour(),
                rule.categories().isEmpty() ? null : rule.categories(), rule.rank());
        return JSON.writeValueAsString(ruleMap(p));
    }
}
