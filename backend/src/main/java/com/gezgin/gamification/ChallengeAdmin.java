package com.gezgin.gamification;

import com.gezgin.common.admin.AdminChange;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.error.ValidationFailedException.FieldViolation;
import com.gezgin.common.graphql.TimeIdCursor;
import com.gezgin.gamification.ChallengeRepository.AdminInstance;
import com.gezgin.gamification.ChallengeRepository.AdminTemplate;
import com.gezgin.gamification.GamificationViews.ChallengeRuleType;
import com.gezgin.place.PlaceCategoryCode;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * The admin face of challenge templates and instances (BR-20.3, ADM-3, ADM-9). A template is a row the generation reads (monthly
 * instances) and the engine reads the instances on every check-in, so a template or one-off instance created here is effective for
 * the running application with nothing to redeploy. The rule is validated by {@link ChallengeRule#parse}, the parser the engine
 * uses. Editing a template never changes an instance that exists (BR-9.1: instances hold a snapshot). The caller (the admin
 * module) checks the role and writes the audit row.
 */
@Service
public class ChallengeAdmin {

    /** {@code AdminChallengeRecurrence}: a monthly template gets an instance for every month, a template with NONE only one-offs. */
    public enum Recurrence { MONTHLY, NONE }

    /** The rule of a template: the type, the target and the parameters of the type. */
    public record RuleInput(ChallengeRuleType type, Integer target, Integer fromHour, Integer toHour,
            List<PlaceCategoryCode> categories) {}

    /** {@code AdminCreateChallengeTemplateInput}. */
    public record CreateTemplateInput(String code, RuleInput rule, Integer rewardPoints, UUID rewardBadgeId,
            Recurrence recurrence, Boolean active, String nameTr, String nameEn) {}

    /** {@code AdminUpdateChallengeTemplateInput}: a null field stays; {@code clearRewardBadge} removes the reward badge. */
    public record UpdateTemplateInput(UUID id, RuleInput rule, Integer rewardPoints, UUID rewardBadgeId,
            Boolean clearRewardBadge, Recurrence recurrence, Boolean active, String nameTr, String nameEn) {}

    /** {@code AdminCreateChallengeInput}: a one-off instance of a template. */
    public record CreateInstanceInput(UUID templateId, Instant startsAt, Instant endsAt, String titleTr, String titleEn) {}

    /** A template as the admin API shows it. */
    public record TemplateRow(UUID id, String code, ChallengeRuleType ruleType, int target, Integer fromHour, Integer toHour,
            List<PlaceCategoryCode> categories, int rewardPoints, UUID rewardBadgeId, Recurrence recurrence, boolean active,
            String nameTr, String nameEn, Instant createdAt) {}

    /** An instance as the admin API shows it. */
    public record InstanceRow(UUID id, UUID templateId, String templateCode, String periodKey, String titleTr,
            String titleEn, ChallengeRuleType ruleType, int target, Integer fromHour, Integer toHour,
            List<PlaceCategoryCode> categories, int rewardPoints, UUID rewardBadgeId, Instant startsAt, Instant endsAt,
            Instant createdAt, long participants, long completions) {}

    /** A page of instances. */
    public record InstancePage(List<InstanceRow> rows, boolean hasNext) {}

    private static final Pattern CODE = Pattern.compile("^[A-Z][A-Z0-9_]{2,39}$");
    private static final int MAX_TARGET = 10_000;
    private static final int MAX_REWARD = 100_000;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ChallengeRepository repository;
    private final ChallengeInstanceService instances;
    private final Clock clock;

    ChallengeAdmin(ChallengeRepository repository, ChallengeInstanceService instances, Clock clock) {
        this.repository = repository;
        this.instances = instances;
        this.clock = clock;
    }

    /** Every template in code order, active or not. */
    @Transactional(readOnly = true)
    public List<TemplateRow> templates() {
        return repository.adminTemplates().stream().map(ChallengeAdmin::view).toList();
    }

    /**
     * Creates a template. An active monthly one gets its instance for the current month at once, through the same generation as
     * the job (idempotent, so the job or a check-in that runs next finds it done).
     */
    @Transactional
    public AdminChange<TemplateRow> createTemplate(CreateTemplateInput input) {
        List<FieldViolation> violations = new ArrayList<>();
        String code = input.code() == null ? "" : input.code().strip();
        if (!CODE.matcher(code).matches()) {
            violations.add(new FieldViolation("code", "Format"));
        }
        Rule rule = rule(input.rule(), violations);
        int reward = reward(input.rewardPoints() == null ? 0 : input.rewardPoints(), violations);
        UUID badge = rewardBadge(input.rewardBadgeId(), violations);
        Recurrence recurrence = input.recurrence() == null ? Recurrence.MONTHLY : input.recurrence();
        String nameTr = text(input.nameTr(), "nameTr", violations);
        String nameEn = text(input.nameEn(), "nameEn", violations);
        if (!violations.isEmpty()) {
            throw new ValidationFailedException(violations);
        }
        if (repository.templateCodeExists(code)) {
            throw new ValidationFailedException("code", "Taken");
        }
        boolean active = input.active() == null || input.active();
        UUID id = UUID.randomUUID();
        repository.insertTemplate(id, code, rule.type(), rule.target(), rule.json(), reward, badge, recurrence.name(), active,
                nameTr, nameEn, clock.instant().truncatedTo(ChronoUnit.MICROS));
        generate(active, recurrence);
        TemplateRow created = view(repository.adminTemplate(id).orElseThrow());
        return AdminChange.create(id, null, snapshot(created), created);
    }

    /** Changes a template; instances that exist keep their snapshot. */
    @Transactional
    public AdminChange<TemplateRow> updateTemplate(UpdateTemplateInput input) {
        AdminTemplate current = repository.lockTemplate(input.id() == null ? new UUID(0, 0) : input.id())
                .orElseThrow(() -> new NotFoundException("No such challenge template"));
        TemplateRow before = view(current);
        List<FieldViolation> violations = new ArrayList<>();
        Rule rule = input.rule() == null ? null : rule(input.rule(), violations);
        int reward = input.rewardPoints() == null ? current.rewardPoints() : reward(input.rewardPoints(), violations);
        UUID badge = current.rewardBadgeId();
        if (Boolean.TRUE.equals(input.clearRewardBadge())) {
            if (input.rewardBadgeId() != null) {
                violations.add(new FieldViolation("rewardBadgeId", "Conflict"));
            }
            badge = null;
        } else if (input.rewardBadgeId() != null) {
            badge = rewardBadge(input.rewardBadgeId(), violations);
        }
        Recurrence recurrence = input.recurrence() == null ? Recurrence.valueOf(current.recurrence()) : input.recurrence();
        boolean active = input.active() == null ? current.active() : input.active();
        String nameTr = input.nameTr() == null ? current.nameTr() : text(input.nameTr(), "nameTr", violations);
        String nameEn = input.nameEn() == null ? current.nameEn() : text(input.nameEn(), "nameEn", violations);
        if (!violations.isEmpty()) {
            throw new ValidationFailedException(violations);
        }
        ChallengeRuleType type = rule == null ? ChallengeRuleType.valueOf(current.ruleType()) : rule.type();
        int target = rule == null ? current.target() : rule.target();
        String params = rule == null ? current.ruleParams() : rule.json();
        repository.updateTemplate(current.id(), type, target, params, reward, badge, recurrence.name(), active, nameTr, nameEn);
        generate(active, recurrence);
        TemplateRow after = view(repository.adminTemplate(current.id()).orElseThrow());
        return AdminChange.update(current.id(), null, snapshot(before), snapshot(after), after);
    }

    /** The instances, latest start first; {@code templateId} narrows to one template. */
    @Transactional(readOnly = true)
    public InstancePage instances(UUID templateId, TimeIdCursor after, int limit) {
        List<AdminInstance> rows = new ArrayList<>(repository.adminInstances(templateId,
                after == null ? null : after.time(), after == null ? null : after.id(), limit + 1));
        boolean hasNext = rows.size() > limit;
        return new InstancePage((hasNext ? rows.subList(0, limit) : rows).stream().map(ChallengeAdmin::view).toList(), hasNext);
    }

    /** Creates a one-off instance through {@link ChallengeInstanceService#createOneOff} (D-082). */
    @Transactional
    public AdminChange<InstanceRow> createInstance(CreateInstanceInput input) {
        List<FieldViolation> violations = new ArrayList<>();
        if (input.templateId() == null) {
            violations.add(new FieldViolation("templateId", "NotNull"));
        }
        if (input.startsAt() == null) {
            violations.add(new FieldViolation("startsAt", "NotNull"));
        }
        if (input.endsAt() == null) {
            violations.add(new FieldViolation("endsAt", "NotNull"));
        }
        String titleTr = input.titleTr() == null ? null : text(input.titleTr(), "titleTr", violations, 160);
        String titleEn = input.titleEn() == null ? null : text(input.titleEn(), "titleEn", violations, 160);
        if (!violations.isEmpty()) {
            throw new ValidationFailedException(violations);
        }
        UUID id = instances.createOneOff(input.templateId(), input.startsAt(), input.endsAt(), titleTr, titleEn);
        InstanceRow created = view(repository.adminInstance(id).orElseThrow());
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("templateId", created.templateId().toString());
        snapshot.put("startsAt", created.startsAt().toString());
        snapshot.put("endsAt", created.endsAt().toString());
        snapshot.put("target", created.target());
        snapshot.put("rewardPoints", created.rewardPoints());
        return AdminChange.create(id, null, snapshot, created);
    }

    /** An active monthly template has its instance for the current month right away (the job would do it within the hour). */
    private void generate(boolean active, Recurrence recurrence) {
        if (active && recurrence == Recurrence.MONTHLY) {
            instances.ensureInstances();
        }
    }

    // ---- views and snapshots ---------------------------------------------------------------------

    private static TemplateRow view(AdminTemplate row) {
        Params p = params(row.ruleParams());
        return new TemplateRow(row.id(), row.code(), ChallengeRuleType.valueOf(row.ruleType()), row.target(), p.fromHour(),
                p.toHour(), categories(p), row.rewardPoints(), row.rewardBadgeId(), Recurrence.valueOf(row.recurrence()),
                row.active(), row.nameTr(), row.nameEn(), row.createdAt());
    }

    private static InstanceRow view(AdminInstance row) {
        Params p = params(row.ruleParams());
        return new InstanceRow(row.id(), row.templateId(), row.templateCode(), row.periodKey(), row.titleTr(), row.titleEn(),
                ChallengeRuleType.valueOf(row.ruleType()), row.target(), p.fromHour(), p.toHour(), categories(p),
                row.rewardPoints(), row.rewardBadgeId(), row.startsAt(), row.endsAt(), row.createdAt(), row.participants(),
                row.completions());
    }

    /** The stored parameters (the keys of {@link ChallengeRule}); a row that cannot be read shows no parameters. */
    private record Params(Integer fromHour, Integer toHour, List<String> categories) {}

    private static Params params(String json) {
        try {
            return JSON.readValue(json == null || json.isBlank() ? "{}" : json, Params.class);
        } catch (RuntimeException e) {
            return new Params(null, null, null);
        }
    }

    private static List<PlaceCategoryCode> categories(Params p) {
        if (p.categories() == null) {
            return List.of();
        }
        List<PlaceCategoryCode> codes = new ArrayList<>();
        for (String name : p.categories()) {
            try {
                codes.add(PlaceCategoryCode.valueOf(name));
            } catch (IllegalArgumentException e) {
                // an unknown code is not shown; the engine ignores such a template as well
            }
        }
        return codes;
    }

    private static Map<String, Object> snapshot(TemplateRow row) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("code", row.code());
        snapshot.put("ruleType", row.ruleType().name());
        snapshot.put("target", row.target());
        snapshot.put("fromHour", row.fromHour());
        snapshot.put("toHour", row.toHour());
        snapshot.put("categories", row.categories().stream().map(Enum::name).toList());
        snapshot.put("rewardPoints", row.rewardPoints());
        snapshot.put("rewardBadgeId", row.rewardBadgeId() == null ? null : row.rewardBadgeId().toString());
        snapshot.put("recurrence", row.recurrence().name());
        snapshot.put("active", row.active());
        snapshot.put("nameTr", row.nameTr());
        snapshot.put("nameEn", row.nameEn());
        return snapshot;
    }

    // ---- validation ------------------------------------------------------------------------------

    /** A validated rule: the type, the target and the JSON of the other parameters. */
    private record Rule(ChallengeRuleType type, int target, String json) {}

    private static Rule rule(RuleInput input, List<FieldViolation> violations) {
        if (input == null || input.type() == null) {
            violations.add(new FieldViolation("rule", "NotNull"));
            return null;
        }
        if (input.target() == null || input.target() < 1 || input.target() > MAX_TARGET) {
            violations.add(new FieldViolation("rule.target", "Range"));
            return null;
        }
        Map<String, Object> given = new LinkedHashMap<>();
        if (input.fromHour() != null) {
            given.put("fromHour", input.fromHour());
        }
        if (input.toHour() != null) {
            given.put("toHour", input.toHour());
        }
        if (input.categories() != null) {
            given.put("categories", input.categories().stream().map(Enum::name).toList());
        }
        String json = JSON.writeValueAsString(given);
        try {
            ChallengeRule.parse(input.type(), input.target(), json);
        } catch (IllegalArgumentException e) {
            violations.add(new FieldViolation("rule." + BadgeAdmin.offendingKey(e.getMessage()), "Invalid"));
            return null;
        }
        return new Rule(input.type(), input.target(), json);
    }

    private static int reward(int value, List<FieldViolation> violations) {
        if (value < 0 || value > MAX_REWARD) {
            violations.add(new FieldViolation("rewardPoints", "Range"));
        }
        return value;
    }

    private UUID rewardBadge(UUID id, List<FieldViolation> violations) {
        if (id != null && !repository.isGrantableBadge(id)) {
            violations.add(new FieldViolation("rewardBadgeId", "NotAllowed"));
        }
        return id;
    }

    private static String text(String value, String field, List<FieldViolation> violations) {
        return text(value, field, violations, 120);
    }

    private static String text(String value, String field, List<FieldViolation> violations, int max) {
        String text = value == null ? "" : value.strip();
        if (text.isEmpty()) {
            violations.add(new FieldViolation(field, "NotBlank"));
        } else if (text.codePointCount(0, text.length()) > max) {
            violations.add(new FieldViolation(field, "Size"));
        }
        return text;
    }
}
