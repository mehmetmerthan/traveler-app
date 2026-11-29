package com.gezgin.gamification;

import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.i18n.Language;
import com.gezgin.gamification.ChallengeRepository.TemplateRow;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Generates the monthly instances of the active recurring templates (BR-9.1). One instance per template and calendar month of
 * the app time zone (BR-1.2), the window being the whole month: {@code [first instant of the month, first instant of the
 * next)}.
 *
 * <p><b>Idempotent and safe to run twice or concurrently (BR-22.5).</b> The unique key {@code (template, period)} decides: an
 * insert for a month that already has its instance does nothing, so a second run, a run on every instance of a cluster or a run
 * racing the first changes nothing.
 *
 * <p><b>Catch-up.</b> For every template the run creates the instances from the month after its latest instance up to the
 * current month, so a downtime of several months is repaired by one run at startup ({@link ChallengeInstanceJob}); a template
 * without any instance gets the current month only (it was never meant to run for earlier months). The current month always has
 * its instance after a run. A missed month is created as a past instance: nobody could progress in it.
 */
@Service
public class ChallengeInstanceService {

    private static final Logger LOG = LoggerFactory.getLogger(ChallengeInstanceService.class);

    private final ChallengeRepository repository;
    private final Clock clock;
    private final ZoneId appZone;

    ChallengeInstanceService(ChallengeRepository repository, Clock clock, ZoneId appZoneId) {
        this.repository = repository;
        this.clock = clock;
        this.appZone = appZoneId;
    }

    /** Runs the generation for the time of the injected clock. */
    @Transactional
    public int ensureInstances() {
        return ensureInstances(clock.instant());
    }

    /**
     * Creates the missing instances up to the month of {@code now}.
     *
     * @return the number of instances created by this call (0 for a repeated run)
     */
    @Transactional
    public int ensureInstances(Instant now) {
        YearMonth current = YearMonth.from(now.atZone(appZone));
        int created = 0;
        for (TemplateRow template : repository.activeMonthlyTemplates()) {
            YearMonth first = repository.latestPeriod(template.id()).map(YearMonth::parse).map(m -> m.plusMonths(1))
                    .filter(m -> !m.isAfter(current)).orElse(current);
            for (YearMonth month = first; !month.isAfter(current); month = month.plusMonths(1)) {
                if (insert(template, month, now)) {
                    created++;
                }
            }
        }
        if (created > 0) {
            LOG.info("Created {} challenge instance(s)", created);
        }
        return created;
    }

    /**
     * Creates a one-off instance of a template (ADM-3, D-082): no period key, the explicit window {@code [startsAt, endsAt)}, and
     * the snapshot of the template's rule and reward that a monthly instance takes, so editing the template later changes
     * nothing here. The instance is read by the engine like any other: a check-in created inside the window moves progress.
     *
     * @param titleTr the Turkish title, or null for the template's name
     * @param titleEn the English title, or null for the template's name
     * @return the id of the new instance
     * @throws NotFoundException for an unknown template
     * @throws ValidationFailedException {@code endsAt/Window} when the window is empty, over a year long or already over
     */
    @Transactional
    public UUID createOneOff(UUID templateId, Instant startsAt, Instant endsAt, String titleTr, String titleEn) {
        Instant now = clock.instant();
        if (!endsAt.isAfter(startsAt) || !endsAt.isAfter(now) || endsAt.isAfter(startsAt.plus(Duration.ofDays(MAX_ONE_OFF_DAYS)))) {
            throw new ValidationFailedException("endsAt", "Window");
        }
        var template = repository.lockTemplate(templateId)
                .orElseThrow(() -> new NotFoundException("No such challenge template"));
        UUID id = UUID.randomUUID();
        repository.insertOneOff(id, templateId, titleTr == null ? template.nameTr() : titleTr,
                titleEn == null ? template.nameEn() : titleEn, startsAt, endsAt, now.truncatedTo(ChronoUnit.MICROS));
        return id;
    }

    /** The longest window of a one-off instance. */
    static final int MAX_ONE_OFF_DAYS = 366;

    private boolean insert(TemplateRow template, YearMonth month, Instant now) {
        String key = month.toString();
        Instant starts = month.atDay(1).atStartOfDay(appZone).toInstant();
        Instant ends = month.plusMonths(1).atDay(1).atStartOfDay(appZone).toInstant();
        return repository.insertInstance(UUID.randomUUID(), template, key,
                title(template.nameTr(), key, Language.TR), title(template.nameEn(), key, Language.EN), starts, ends,
                now.truncatedTo(ChronoUnit.MICROS));
    }

    /** The instance title: the name and the month, for example "Night Traveler — December 2026" (BR-9.1). */
    static String title(String name, String month, Language language) {
        return name + " \u2014 " + BadgeTexts.monthLabel(month, language);
    }
}
