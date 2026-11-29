package com.gezgin.checkin;

import com.gezgin.checkin.CheckInInputs.CheckInPositionInput;
import com.gezgin.checkin.CheckInInputs.CreateCheckInInput;
import com.gezgin.checkin.CheckInInputs.DeleteCheckInInput;
import com.gezgin.checkin.CheckInInputs.UpdateCheckInInput;
import com.gezgin.checkin.CheckInRepository.CheckInRow;
import com.gezgin.checkin.CheckInRepository.NewCheckIn;
import com.gezgin.checkin.CheckInRepository.Previous;
import com.gezgin.checkin.CheckInViews.CheckInResultView;
import com.gezgin.checkin.CheckInViews.CheckInView;
import com.gezgin.checkin.CheckInViews.DeleteCheckInPayloadView;
import com.gezgin.common.error.ErrorCode;
import com.gezgin.common.error.ForbiddenException;
import com.gezgin.common.error.GezginException;
import com.gezgin.common.error.LocationInaccurateException;
import com.gezgin.common.error.LocationRequiredException;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.PlaceNotFoundException;
import com.gezgin.common.error.RateLimitedException;
import com.gezgin.common.error.TooFarFromPlaceException;
import com.gezgin.common.error.UnauthenticatedException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.error.ValidationFailedException.FieldViolation;
import com.gezgin.common.geo.GeoDistance;
import com.gezgin.common.settings.RuntimeSettings;
import com.gezgin.common.settings.Settings;
import com.gezgin.media.AttachmentType;
import com.gezgin.media.MediaService;
import com.gezgin.place.PlaceDirectory;
import com.gezgin.place.PlaceDirectory.PlaceInfo;
import com.gezgin.profile.ProfileDirectory;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The check-in lifecycle: creating with the BR-3 pipeline and the BR-5 side effects, editing (BR-6.1) and deleting
 * (BR-6.2, BR-6.3, BR-6.7). Every operation is one transaction; creating and deleting first lock the statistics row of the
 * user, so everything one user does to their check-ins runs one request after the other (BR-22.3, BR-22.4). Every
 * rule value comes from {@link RuntimeSettings} (BR-2) and every time from the injected clock (BR-1.8).
 *
 * <p>Decisions of P3-03 (details in DATA_MODEL section 10, API_CONTRACT section 11 and D-060):
 * the reason reported when several apply is the most serious one ({@link CheckInChecks#reason}); implausible travel
 * compares with the user's most recent check-in, deleted ones included, using the positions of the two places; a
 * moderation flag is set whenever BR-3.9 or BR-3.10 applies; a replay of a since-deleted check-in is {@code NOT_FOUND};
 * deleting a check-in deletes its photos at once.
 */
@Service
class CheckInService {

    private static final Duration HOUR = Duration.ofHours(1);

    private final CheckInRepository repository;
    private final CheckInAccess access;
    private final CheckInViewAssembler assembler;
    private final PlaceDirectory places;
    private final MediaService media;
    private final ProfileDirectory profiles;
    private final RuntimeSettings settings;
    private final Clock clock;
    private final ZoneId appZone;
    private final ApplicationEventPublisher events;

    CheckInService(CheckInRepository repository, CheckInAccess access, CheckInViewAssembler assembler,
            PlaceDirectory places, MediaService media, ProfileDirectory profiles, RuntimeSettings settings,
            Clock clock, ZoneId appZoneId, ApplicationEventPublisher events) {
        this.repository = repository;
        this.access = access;
        this.assembler = assembler;
        this.places = places;
        this.media = media;
        this.profiles = profiles;
        this.settings = settings;
        this.clock = clock;
        this.appZone = appZoneId;
        this.events = events;
    }

    /** A valid input after BR-3.3: the parsed ids and the normalized caption. */
    private record ValidInput(UUID placeId, String caption, List<UUID> mediaIds) {}

    // ---- create -----------------------------------------------------------------------------------

    /**
     * BR-3.2 to BR-3.10 in order, then BR-5 steps 1 to 3 and the {@link CheckInCreated} event, all in one
     * transaction. BR-3.1 (signed in, verified, not suspended) is enforced before the resolver runs.
     */
    @Transactional
    CheckInResultView create(UUID viewerId, CreateCheckInInput input) {
        if (input == null) {
            throw new ValidationFailedException("input", "NotNull");
        }
        UUID requestId = CheckInValidation.requireUuid(input.clientRequestId(), "clientRequestId");
        // Serialize this user's check-ins first: a concurrent duplicate waits here and then finds the first one's row.
        if (!repository.lockUser(viewerId)) {
            throw new UnauthenticatedException();
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);

        // BR-3.2 idempotency.
        Optional<CheckInRow> existing = repository.findByRequest(viewerId, requestId);
        if (existing.isPresent()) {
            return replay(viewerId, existing.get());
        }
        // BR-3.3 input.
        ValidInput valid = validate(viewerId, input);
        // BR-3.4 place.
        PlaceInfo place = places.findActive(valid.placeId()).orElseThrow(PlaceNotFoundException::new);
        // BR-3.5 location quality.
        CheckInPositionInput position = input.position();
        if (position == null) {
            throw new LocationRequiredException();
        }
        int maxAccuracy = settings.get(Settings.CHECKIN_MAX_ACCURACY_METERS);
        if (position.accuracyMeters() == null || position.accuracyMeters() > maxAccuracy) {
            throw new LocationInaccurateException(maxAccuracy);
        }
        // BR-3.6 distance.
        double distance = GeoDistance.meters(position.latitude(), position.longitude(), place.latitude(), place.longitude());
        int allowed = place.effectiveRadiusMeters();
        if (distance > allowed) {
            throw new TooFarFromPlaceException((int) Math.ceil(distance), allowed);
        }
        // BR-3.7 rate limits.
        enforceRateLimits(viewerId, now);

        // BR-3.8 to BR-3.10: saved, but not scoring.
        boolean cooldown = repository.existsAtPlaceAfter(viewerId, place.id(),
                now.minus(Duration.ofHours(settings.get(Settings.CHECKIN_SAME_PLACE_COOLDOWN_HOURS))));
        boolean implausible = isImplausible(viewerId, place, now);
        boolean mocked = position.isMocked();
        NonScoringReason reason = CheckInChecks.reason(mocked, implausible, cooldown);
        NonScoringReason flag = mocked ? NonScoringReason.MOCKED_LOCATION
                : implausible ? NonScoringReason.IMPLAUSIBLE_TRAVEL : null;

        // BR-5 step 1: the check-in and its photos.
        UUID checkInId = UUID.randomUUID();
        repository.insert(new NewCheckIn(checkInId, viewerId, place.id(), valid.caption(), requestId,
                position.latitude(), position.longitude(), position.accuracyMeters(), mocked,
                (int) Math.ceil(distance), reason == null, reason, flag, valid.mediaIds().size(), now));
        attachPhotos(viewerId, checkInId, valid.mediaIds(), List.of());

        // BR-5 step 2: the visit; step 3: the counters.
        boolean firstPlace = repository.addVisit(viewerId, place.id(), now) == 1;
        String cityKey = CheckInChecks.cityKey(place);
        boolean firstCity = firstPlace && cityKey != null
                && !repository.visitedOtherPlaceInCity(viewerId, place.id(), cityKey);
        boolean firstCountry = firstPlace
                && !repository.visitedOtherPlaceInCountry(viewerId, place.id(), place.countryCode());
        repository.adjustStats(viewerId, 1, firstPlace ? 1 : 0, firstCity ? 1 : 0, firstCountry ? 1 : 0);

        // BR-5 steps 4 to 8: the listeners of Phase 5 join this transaction and fill the awards.
        CheckInAwards awards = new CheckInAwards();
        events.publishEvent(new CheckInCreated(checkInId, viewerId, place.id(), now, reason == null, reason,
                valid.mediaIds().size(), firstPlace, firstCity, firstCountry, cityKey, place.countryCode(), awards));
        if (!awards.isEmpty()) {
            repository.setAwards(checkInId, awards.toJson());
        }
        CheckInRow saved = repository.find(checkInId).orElseThrow(() -> new IllegalStateException("check-in vanished"));
        return result(viewerId, saved, false, awards);
    }

    /** The stored result of an earlier request (BR-3.2); a check-in deleted since is gone for the viewer (NOT_FOUND). */
    private CheckInResultView replay(UUID viewerId, CheckInRow row) {
        if (row.deleted()) {
            throw new NotFoundException("No such check-in");
        }
        return result(viewerId, row, true, CheckInAwards.fromJson(row.awardsJson()));
    }

    private CheckInResultView result(UUID viewerId, CheckInRow row, boolean replay, CheckInAwards awards) {
        CheckInView view = assembler.assembleOne(viewerId, row)
                .orElseThrow(() -> new IllegalStateException("check-in cannot be shown to its author"));
        return new CheckInResultView(view, replay, row.scoringEligible(), row.nonScoringReason(), awards,
                profiles.own(viewerId));
    }

    /** BR-3.3: everything that can be checked without the place. */
    private ValidInput validate(UUID viewerId, CreateCheckInInput input) {
        List<FieldViolation> violations = new ArrayList<>();
        UUID placeId = CheckInValidation.uuidOrNull(input.placeId());
        if (placeId == null) {
            violations.add(new FieldViolation("placeId", "Format"));
        }
        String caption = CheckInValidation.normalizedCaption(input.caption());
        CheckInValidation.checkCaption(caption, settings.get(Settings.CHECKIN_CAPTION_MAX_LENGTH), violations);
        List<UUID> mediaIds = CheckInValidation.mediaIds(input.mediaIds(), settings.get(Settings.CHECKIN_MAX_PHOTOS),
                violations);
        CheckInValidation.checkPosition(input.position(), violations);
        if (!violations.isEmpty()) {
            throw new ValidationFailedException(violations);
        }
        requireUsableUploads(viewerId, mediaIds);
        return new ValidInput(placeId, caption, mediaIds);
    }

    /** Every id must be an upload of the viewer that is still unattached (BR-3.3). */
    private void requireUsableUploads(UUID viewerId, List<UUID> mediaIds) {
        if (!mediaIds.isEmpty() && !media.unattachedUploadsOf(viewerId, mediaIds).containsAll(mediaIds)) {
            throw new ValidationFailedException("mediaIds", "Unavailable");
        }
    }

    /**
     * BR-3.7: fewer than {@code checkin.maxPerHour} in the last hour and fewer than {@code checkin.maxPerDay} since the
     * start of the current day in the app timezone, deleted check-ins included. The answer says when the stricter of the
     * two limits lets the viewer in again.
     */
    private void enforceRateLimits(UUID viewerId, Instant now) {
        int perHour = settings.get(Settings.CHECKIN_MAX_PER_HOUR);
        int perDay = settings.get(Settings.CHECKIN_MAX_PER_DAY);
        long retryAfter = 0;
        List<Instant> lastHour = repository.createdAfter(viewerId, now.minus(HOUR));
        if (lastHour.size() >= perHour) {
            retryAfter = CheckInChecks.slidingRetryAfterSeconds(lastHour, perHour, HOUR, now);
        }
        ZonedDateTime startOfDay = now.atZone(appZone).toLocalDate().atStartOfDay(appZone);
        if (repository.countSince(viewerId, startOfDay.toInstant()) >= perDay) {
            retryAfter = Math.max(retryAfter,
                    CheckInChecks.secondsUntil(now, startOfDay.toLocalDate().plusDays(1).atStartOfDay(appZone).toInstant()));
        }
        if (retryAfter > 0) {
            throw new RateLimitedException(retryAfter);
        }
    }

    /** BR-3.9: compared with the most recent check-in of the viewer, deleted ones included, by the positions of the two places. */
    private boolean isImplausible(UUID viewerId, PlaceInfo place, Instant now) {
        Optional<Previous> previous = repository.latest(viewerId);
        if (previous.isEmpty()) {
            return false;
        }
        double distanceKm = GeoDistance.meters(previous.get().latitude(), previous.get().longitude(),
                place.latitude(), place.longitude()) / 1000.0;
        return CheckInChecks.implausibleTravel(distanceKm, Duration.between(previous.get().createdAt(), now),
                settings.get(Settings.CHECKIN_MIN_DISTANCE_FOR_SPEED_CHECK_KM),
                settings.get(Settings.CHECKIN_MAX_SPEED_KMH));
    }

    /** Attaches the new media (in the given order) and writes the photo rows; ids in {@code kept} are already attached. */
    private void attachPhotos(UUID viewerId, UUID checkInId, List<UUID> orderedMediaIds, List<UUID> kept) {
        for (int position = 0; position < orderedMediaIds.size(); position++) {
            UUID mediaId = orderedMediaIds.get(position);
            if (!kept.contains(mediaId)) {
                try {
                    media.attach(viewerId, mediaId, AttachmentType.CHECKIN, checkInId);
                } catch (GezginException e) {
                    if (e.code() == ErrorCode.MEDIA_INVALID) {
                        throw new ValidationFailedException("mediaIds", "Unavailable");
                    }
                    throw e;
                }
            }
            repository.insertPhoto(checkInId, position, mediaId);
        }
    }

    // ---- update -----------------------------------------------------------------------------------

    /**
     * BR-6.1, BR-4.8: only the owner changes the caption and the photos; points and progress never change. NOT_FOUND
     * (unknown, deleted, hidden from the viewer) comes before FORBIDDEN (visible, not the viewer's). A call that changes
     * nothing leaves {@code editedAt} alone.
     */
    @Transactional
    CheckInView update(UUID viewerId, UpdateCheckInInput input) {
        if (input == null) {
            throw new ValidationFailedException("input", "NotNull");
        }
        UUID id = CheckInValidation.requireUuid(input.checkInId(), "checkInId");
        requireOwned(viewerId, repository.find(id).orElseThrow(() -> new NotFoundException("No such check-in")));
        // Same lock order as create and delete (account, statistics, check-in, media), so an account deletion cannot deadlock.
        if (!repository.lockUser(viewerId)) {
            throw new UnauthenticatedException();
        }
        CheckInRow row = repository.findForUpdate(id).filter(r -> !r.deleted())
                .orElseThrow(() -> new NotFoundException("No such check-in"));

        List<FieldViolation> violations = new ArrayList<>();
        String caption = row.caption();
        if (input.caption() != null) {
            caption = CheckInValidation.normalizedCaption(input.caption());
            CheckInValidation.checkCaption(caption, settings.get(Settings.CHECKIN_CAPTION_MAX_LENGTH), violations);
        }
        List<UUID> newMedia = input.mediaIds() == null ? null
                : CheckInValidation.mediaIds(input.mediaIds(), settings.get(Settings.CHECKIN_MAX_PHOTOS), violations);
        if (!violations.isEmpty()) {
            throw new ValidationFailedException(violations);
        }

        boolean changed = !Objects.equals(caption, row.caption());
        if (newMedia != null) {
            List<UUID> current = repository.photoMediaIds(id);
            if (!newMedia.equals(current)) {
                Set<UUID> kept = new HashSet<>(current);
                requireUsableUploads(viewerId, newMedia.stream().filter(m -> !kept.contains(m)).toList());
                repository.deletePhotos(id);
                attachPhotos(viewerId, id, newMedia, current);
                current.stream().filter(m -> !newMedia.contains(m)).forEach(media::discard);
                changed = true;
            }
        }
        if (changed) {
            repository.update(id, caption, clock.instant().truncatedTo(ChronoUnit.MICROS));
        }
        CheckInRow updated = repository.find(id).orElseThrow(() -> new IllegalStateException("check-in vanished"));
        return assembler.assembleOne(viewerId, updated)
                .orElseThrow(() -> new IllegalStateException("check-in cannot be shown to its author"));
    }

    // ---- delete -----------------------------------------------------------------------------------

    /**
     * BR-6.2, BR-6.3, BR-6.7: soft delete by the owner, idempotent. The visit and the counters are corrected, the photos
     * are deleted (rows now, files after commit) and {@link CheckInDeleted} is published, all in one transaction.
     */
    @Transactional
    DeleteCheckInPayloadView delete(UUID viewerId, DeleteCheckInInput input) {
        if (input == null) {
            throw new ValidationFailedException("input", "NotNull");
        }
        UUID id = CheckInValidation.requireUuid(input.checkInId(), "checkInId");
        CheckInRow found = repository.find(id).orElseThrow(() -> new NotFoundException("No such check-in"));
        if (found.userId().equals(viewerId)) {
            if (!repository.lockUser(viewerId)) {
                throw new UnauthenticatedException();
            }
            CheckInRow row = repository.findForUpdate(id).orElseThrow(() -> new NotFoundException("No such check-in"));
            if (!row.deleted()) {
                applyDelete(viewerId, row);
            }
        } else {
            requireOwned(viewerId, found);
        }
        return new DeleteCheckInPayloadView(true, profiles.own(viewerId));
    }


    // ---- removal by a moderator (P6-01) ------------------------------------------------------------

    /**
     * Removes a check-in on behalf of an administrator (ADM-6): the same operation as the owner's delete, {@link #applyDelete},
     * run for the owner of the check-in, so the visit and the counters are corrected, the points are reversed and the
     * challenges recounted by the listeners of {@link CheckInDeleted}, earned badges stay, and the photos' files go after the
     * commit. Locks as the owner's delete does (account, statistics, check-in).
     *
     * @return true when the check-in was live and is deleted now, false when it was already deleted (idempotent)
     * @throws NotFoundException for an unknown check-in
     */
    @Transactional
    boolean removeAsModerator(UUID checkInId) {
        CheckInRow found = repository.find(checkInId).orElseThrow(() -> new NotFoundException("No such check-in"));
        if (!repository.lockUser(found.userId())) {
            throw new NotFoundException("No such check-in");
        }
        CheckInRow row = repository.findForUpdate(checkInId).orElseThrow(() -> new NotFoundException("No such check-in"));
        if (row.deleted()) {
            return false;
        }
        applyDelete(row.userId(), row);
        return true;
    }

    /**
     * Removes one photo (its media id, {@code Photo.id}) from its check-in on behalf of an administrator: the same effect as the
     * owner removing it in an edit (the row goes, the file is deleted after the commit, the other photos keep their order, the
     * check-in's photo count of creation is unchanged, BR-4.8).
     *
     * @return true when the photo was attached and is removed now
     * @throws NotFoundException for a photo that is not attached to a live check-in
     */
    @Transactional
    boolean removePhotoAsModerator(UUID mediaId) {
        UUID checkInId = repository.checkInOfPhoto(mediaId).orElseThrow(() -> new NotFoundException("No such photo"));
        CheckInRow found = repository.find(checkInId).orElseThrow(() -> new NotFoundException("No such photo"));
        if (!repository.lockUser(found.userId())) {
            throw new NotFoundException("No such photo");
        }
        CheckInRow row = repository.findForUpdate(checkInId).filter(r -> !r.deleted())
                .orElseThrow(() -> new NotFoundException("No such photo"));
        List<UUID> current = repository.photoMediaIds(row.id());
        if (!current.contains(mediaId)) {
            return false;
        }
        repository.deletePhotos(row.id());
        int position = 0;
        for (UUID kept : current) {
            if (!kept.equals(mediaId)) {
                repository.insertPhoto(row.id(), position++, kept);
            }
        }
        media.discard(mediaId);
        return true;
    }

    private void applyDelete(UUID viewerId, CheckInRow row) {
        repository.softDelete(row.id(), clock.instant().truncatedTo(ChronoUnit.MICROS));
        List<UUID> photos = repository.photoMediaIds(row.id());
        repository.deletePhotos(row.id());
        photos.forEach(media::discard);

        PlaceInfo place = places.find(row.placeId()).orElseThrow(() -> new IllegalStateException("place vanished"));
        boolean placeGone = repository.recountVisit(viewerId, row.placeId()).isEmpty();
        String cityKey = CheckInChecks.cityKey(place);
        boolean cityGone = placeGone && cityKey != null
                && !repository.visitedOtherPlaceInCity(viewerId, row.placeId(), cityKey);
        boolean countryGone = placeGone
                && !repository.visitedOtherPlaceInCountry(viewerId, row.placeId(), place.countryCode());
        repository.adjustStats(viewerId, -1, placeGone ? -1 : 0, cityGone ? -1 : 0, countryGone ? -1 : 0);

        events.publishEvent(new CheckInDeleted(row.id(), viewerId, row.placeId(), row.createdAt(),
                row.scoringEligible(), placeGone, cityGone, countryGone, cityKey, place.countryCode()));
    }

    /**
     * A check-in of someone else is NOT_FOUND when it is deleted or hidden from the viewer and FORBIDDEN when it is
     * visible (BR-6.1); a deleted check-in of the viewer is left to the caller.
     */
    private void requireOwned(UUID viewerId, CheckInRow row) {
        if (row.userId().equals(viewerId)) {
            if (row.deleted()) {
                throw new NotFoundException("No such check-in");
            }
            return;
        }
        if (row.deleted() || !access.mayView(viewerId, row.userId())) {
            throw new NotFoundException("No such check-in");
        }
        throw new ForbiddenException("Only the author may change a check-in");
    }
}
