-- Check-ins (P3-03, DATA_MODEL section 3, BR-3, BR-5, BR-6). A check-in is soft-deleted (deleted_at) and keeps counting
-- for the cooldown and the rate limits (BR-6.2), so its row stays.
CREATE TABLE checkin (
    id                UUID             PRIMARY KEY,
    user_id           UUID             NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    place_id          UUID             NOT NULL REFERENCES place (id),
    caption           TEXT,
    client_request_id UUID             NOT NULL,
    -- The device position, its accuracy and the mocked flag are stored only for audit and are never exposed (BR-3.11).
    device_lat        DOUBLE PRECISION NOT NULL CHECK (device_lat BETWEEN -90 AND 90),
    device_lng        DOUBLE PRECISION NOT NULL CHECK (device_lng BETWEEN -180 AND 180),
    device_accuracy_m DOUBLE PRECISION NOT NULL CHECK (device_accuracy_m >= 0),
    device_mocked     BOOLEAN          NOT NULL,
    -- Distance between the device and the place, rounded up to whole meters, as the validation measured it.
    distance_m        INTEGER          NOT NULL CHECK (distance_m >= 0),
    scoring_eligible  BOOLEAN          NOT NULL,
    ineligible_reason VARCHAR(30)      CHECK (ineligible_reason IN ('SAME_PLACE_COOLDOWN', 'IMPLAUSIBLE_TRAVEL', 'MOCKED_LOCATION')),
    -- Set when BR-3.9 or BR-3.10 applied, whatever reason was reported: the list moderation reads (P4-05, P6-01).
    moderation_flag   VARCHAR(30)      CHECK (moderation_flag IN ('IMPLAUSIBLE_TRAVEL', 'MOCKED_LOCATION')),
    -- What Phase 5 awarded to this check-in (points lines, badge and challenge ids), so a replay reproduces the result.
    awards            JSONB            NOT NULL DEFAULT '{}'::jsonb,
    like_count        INTEGER          NOT NULL DEFAULT 0 CHECK (like_count >= 0),
    comment_count     INTEGER          NOT NULL DEFAULT 0 CHECK (comment_count >= 0),
    created_at        TIMESTAMPTZ      NOT NULL,
    edited_at         TIMESTAMPTZ,
    deleted_at        TIMESTAMPTZ,
    CONSTRAINT ck_checkin_reason CHECK (
        (scoring_eligible AND ineligible_reason IS NULL) OR (NOT scoring_eligible AND ineligible_reason IS NOT NULL)),
    -- BR-3.2, BR-22.1: the final guard against a duplicate request.
    CONSTRAINT uq_checkin_user_request UNIQUE (user_id, client_request_id)
);

-- Journey of a user, and the rate-limit and implausible-travel lookups (all of them include deleted rows).
CREATE INDEX ix_checkin_user_created ON checkin (user_id, created_at DESC, id DESC);
-- Cooldown (BR-3.8) and the check-ins of a user at one place.
CREATE INDEX ix_checkin_user_place_created ON checkin (user_id, place_id, created_at DESC);
-- Check-ins at a place (BR-13.3).
CREATE INDEX ix_checkin_place_created ON checkin (place_id, created_at DESC, id DESC) WHERE deleted_at IS NULL;
-- Feed-friendly index (Phase 4).
CREATE INDEX ix_checkin_created ON checkin (created_at DESC, id DESC) WHERE deleted_at IS NULL;
-- Flagged check-ins for moderation.
CREATE INDEX ix_checkin_flagged ON checkin (created_at DESC) WHERE moderation_flag IS NOT NULL;

-- Photos of a check-in in the author's order. The count limit is a runtime setting (checkin.maxPhotos), so only the
-- position is constrained. A media object belongs to at most one check-in.
CREATE TABLE checkin_photo (
    checkin_id UUID     NOT NULL REFERENCES checkin (id) ON DELETE CASCADE,
    position   SMALLINT NOT NULL CHECK (position >= 0),
    media_id   UUID     NOT NULL REFERENCES media_object (id) ON DELETE CASCADE,
    PRIMARY KEY (checkin_id, position),
    CONSTRAINT uq_checkin_photo_media UNIQUE (media_id)
);
