package com.gezgin.checkin;

import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.error.ValidationFailedException.FieldViolation;
import com.gezgin.checkin.CheckInInputs.CheckInPositionInput;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Input checks shared by creating and editing a check-in (BR-3.3, API_CONTRACT section 10, "Input rules"). */
final class CheckInValidation {

    private CheckInValidation() {}

    /** A UUID argument; a malformed value is {@code VALIDATION_FAILED} on {@code field} with rule {@code Format}. */
    static UUID requireUuid(String raw, String field) {
        UUID id = uuidOrNull(raw);
        if (id == null) {
            throw new ValidationFailedException(field, "Format");
        }
        return id;
    }

    static UUID uuidOrNull(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return UUID.fromString(raw.strip());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** The caption as stored: trimmed, and null when nothing is left (empty means none). */
    static String normalizedCaption(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** Records a violation when the caption is longer than {@code maxLength} characters (code points). */
    static void checkCaption(String normalized, int maxLength, List<FieldViolation> violations) {
        if (normalized != null && normalized.codePointCount(0, normalized.length()) > maxLength) {
            violations.add(new FieldViolation("caption", "Size"));
        }
    }

    /**
     * Parses a list of media ids: at most {@code maxPhotos}, well-formed, without duplicates. Violations are added to
     * {@code violations}; whether the media are the viewer's and unattached is checked against the database by the caller.
     * Null means an empty list.
     */
    static List<UUID> mediaIds(List<String> raw, int maxPhotos, List<FieldViolation> violations) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        if (raw.size() > maxPhotos) {
            violations.add(new FieldViolation("mediaIds", "Size"));
            return List.of();
        }
        List<UUID> ids = new ArrayList<>(raw.size());
        Set<UUID> seen = new HashSet<>();
        boolean malformed = false;
        boolean duplicated = false;
        for (String value : raw) {
            UUID id = uuidOrNull(value);
            if (id == null) {
                malformed = true;
            } else if (!seen.add(id)) {
                duplicated = true;
            } else {
                ids.add(id);
            }
        }
        if (malformed) {
            violations.add(new FieldViolation("mediaIds", "Format"));
        }
        if (duplicated) {
            violations.add(new FieldViolation("mediaIds", "Unique"));
        }
        return ids;
    }

    /** The range rules of a device position (the position itself being absent is LOCATION_REQUIRED, a later step). */
    static void checkPosition(CheckInPositionInput position, List<FieldViolation> violations) {
        if (position == null) {
            return;
        }
        if (Double.isNaN(position.latitude()) || position.latitude() < -90 || position.latitude() > 90) {
            violations.add(new FieldViolation("position.latitude", "Range"));
        }
        if (Double.isNaN(position.longitude()) || position.longitude() < -180 || position.longitude() > 180) {
            violations.add(new FieldViolation("position.longitude", "Range"));
        }
        Double accuracy = position.accuracyMeters();
        if (accuracy != null && (Double.isNaN(accuracy) || accuracy < 0)) {
            violations.add(new FieldViolation("position.accuracyMeters", "Range"));
        }
    }
}
