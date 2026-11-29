-- P5-04: the challenge engine (BR-9, BR-4.6, BR-6.6, SEED_CATALOG section 5).

-- A template is the rule, the reward and the recurrence of a challenge (BR-9.1); the rule is data (`rule_type`, `target` and the
-- other parameters in `rule_params`: see DATA_MODEL section 10), so no threshold or reward is in code. `reward_points` is the
-- amount of BR-4.6 (0 allowed: the challenge then rewards only a badge). The condition text of a challenge is built from the rule,
-- so only the names are stored, per language.
CREATE TABLE challenge_template (
    id              UUID         PRIMARY KEY,
    code            VARCHAR(40)  NOT NULL,
    rule_type       VARCHAR(32)  NOT NULL,
    target          INTEGER      NOT NULL,
    rule_params     JSONB        NOT NULL DEFAULT '{}'::jsonb,
    reward_points   INTEGER      NOT NULL,
    reward_badge_id UUID         REFERENCES badge (id),
    recurrence      VARCHAR(8)   NOT NULL,
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    name_tr         VARCHAR(120) NOT NULL,
    name_en         VARCHAR(120) NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_challenge_template_code UNIQUE (code),
    CONSTRAINT ck_challenge_template_rule CHECK (rule_type IN ('CHECKINS_IN_HOURS', 'PHOTO_CHECKINS', 'CONSECUTIVE_DAYS',
        'BADGES_EARNED', 'WEEKEND_CHECKINS', 'CATEGORY_DISTINCT_PLACES', 'NEW_CITIES', 'TOTAL_CHECKINS')),
    CONSTRAINT ck_challenge_template_target CHECK (target > 0),
    CONSTRAINT ck_challenge_template_reward CHECK (reward_points >= 0),
    CONSTRAINT ck_challenge_template_recurrence CHECK (recurrence IN ('MONTHLY', 'NONE'))
);

-- An instance is one run of a template over a window [starts_at, ends_at) (BR-9.1). It carries a snapshot of the rule and the
-- reward, so editing a template never changes a running or finished challenge. `period_key` is the app-timezone month
-- (YYYY-MM) of a monthly instance and NULL for a one-off one; the unique key makes the generation job idempotent
-- (BR-22.5): the same (template, month) is inserted once however often or concurrently the job runs, and it ignores NULL, so a
-- template may have several one-off instances.
CREATE TABLE challenge (
    id              UUID         PRIMARY KEY,
    template_id     UUID         NOT NULL REFERENCES challenge_template (id),
    period_key      CHAR(7),
    title_tr        VARCHAR(160) NOT NULL,
    title_en        VARCHAR(160) NOT NULL,
    rule_type       VARCHAR(32)  NOT NULL,
    target          INTEGER      NOT NULL,
    rule_params     JSONB        NOT NULL DEFAULT '{}'::jsonb,
    reward_points   INTEGER      NOT NULL,
    reward_badge_id UUID         REFERENCES badge (id),
    starts_at       TIMESTAMPTZ  NOT NULL,
    ends_at         TIMESTAMPTZ  NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_challenge_template_period UNIQUE (template_id, period_key),
    CONSTRAINT ck_challenge_period_key CHECK (period_key IS NULL OR period_key ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    CONSTRAINT ck_challenge_window CHECK (ends_at > starts_at),
    CONSTRAINT ck_challenge_target CHECK (target > 0),
    CONSTRAINT ck_challenge_reward CHECK (reward_points >= 0)
);
-- The instances running at a moment (the check-in path and the active list) and the ended ones (the past list).
CREATE INDEX ix_challenge_ends ON challenge (ends_at, starts_at);
CREATE INDEX ix_challenge_template ON challenge (template_id, period_key DESC);
CREATE INDEX ix_challenge_reward_badge ON challenge (reward_badge_id) WHERE reward_badge_id IS NOT NULL;

-- The progress of a user in an instance (BR-9.2: the row is created when the user's first relevant check-in changes progress, so
-- an instance without a row means progress 0). `status` is ACTIVE or COMPLETED; expiry (BR-9.5) is not stored: an ACTIVE row
-- of an ended instance is reported as EXPIRED. The row is completed at most once (BR-9.4): the primary key allows one row per
-- (user, instance) and the transition ACTIVE to COMPLETED is a conditional update. BR-9.7: progress is within [0, target].
CREATE TABLE user_challenge (
    user_id      UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    challenge_id UUID        NOT NULL REFERENCES challenge (id) ON DELETE CASCADE,
    progress     INTEGER     NOT NULL DEFAULT 0,
    target       INTEGER     NOT NULL,
    status       VARCHAR(12) NOT NULL DEFAULT 'ACTIVE',
    completed_at TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL,
    updated_at   TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (user_id, challenge_id),
    CONSTRAINT ck_user_challenge_status CHECK (status IN ('ACTIVE', 'COMPLETED')),
    CONSTRAINT ck_user_challenge_progress CHECK (progress >= 0 AND progress <= target),
    CONSTRAINT ck_user_challenge_completed CHECK ((status = 'COMPLETED') = (completed_at IS NOT NULL)
                                                  AND (status <> 'COMPLETED' OR progress = target))
);
CREATE INDEX ix_user_challenge_challenge ON user_challenge (challenge_id);
-- The completed list: most recent completion first.
CREATE INDEX ix_user_challenge_completed ON user_challenge (user_id, completed_at DESC, challenge_id DESC)
    WHERE status = 'COMPLETED';

-- V11 left the challenge reference of a notification without a foreign key until the table existed.
ALTER TABLE notification ADD CONSTRAINT fk_notification_challenge FOREIGN KEY (challenge_id)
    REFERENCES challenge (id) ON DELETE CASCADE;
CREATE INDEX ix_notification_challenge ON notification (challenge_id) WHERE challenge_id IS NOT NULL;

-- The twelve templates of SEED_CATALOG section 5. Ids are derived from the code so the seed is idempotent; none has a reward badge.
INSERT INTO challenge_template (id, code, rule_type, target, rule_params, reward_points, recurrence, name_tr, name_en) VALUES
    (md5('gezgin-challenge:NIGHT_TRAVELER')::uuid, 'NIGHT_TRAVELER', 'CHECKINS_IN_HOURS', 3,
        '{"fromHour": 21, "toHour": 6}', 100, 'MONTHLY', 'Gece Gezgini', 'Night Traveler'),
    (md5('gezgin-challenge:DAY_TRAVELER')::uuid, 'DAY_TRAVELER', 'CHECKINS_IN_HOURS', 5,
        '{"fromHour": 6, "toHour": 18}', 75, 'MONTHLY', 'Gündüz Gezgini', 'Day Traveler'),
    (md5('gezgin-challenge:PHOTO_CHECKIN')::uuid, 'PHOTO_CHECKIN', 'PHOTO_CHECKINS', 5,
        '{}', 75, 'MONTHLY', 'Fotoğraflı Check-in', 'Photo Check-in'),
    (md5('gezgin-challenge:MARATHON_3')::uuid, 'MARATHON_3', 'CONSECUTIVE_DAYS', 3,
        '{}', 100, 'MONTHLY', '3 Günlük Maraton', '3-Day Marathon'),
    (md5('gezgin-challenge:BADGE_COMPLETION')::uuid, 'BADGE_COMPLETION', 'BADGES_EARNED', 3,
        '{}', 150, 'MONTHLY', 'Rozet Tamamlama', 'Badge Completion'),
    (md5('gezgin-challenge:WEEKEND_TRAVELER')::uuid, 'WEEKEND_TRAVELER', 'WEEKEND_CHECKINS', 4,
        '{}', 75, 'MONTHLY', 'Hafta Sonu Gezgini', 'Weekend Traveler'),
    (md5('gezgin-challenge:MUSEUM_EXPLORER')::uuid, 'MUSEUM_EXPLORER', 'CATEGORY_DISTINCT_PLACES', 3,
        '{"categories": ["MUSEUM"]}', 100, 'MONTHLY', 'Müze Kaşifi', 'Museum Explorer'),
    (md5('gezgin-challenge:HISTORIC_HUNTER')::uuid, 'HISTORIC_HUNTER', 'CATEGORY_DISTINCT_PLACES', 5,
        '{"categories": ["HISTORIC_SITE", "ANCIENT_CITY", "MONUMENT"]}', 125, 'MONTHLY', 'Tarihi Mekân Avcısı',
        'Historic Site Hunter'),
    (md5('gezgin-challenge:MARATHON_7')::uuid, 'MARATHON_7', 'CONSECUTIVE_DAYS', 7,
        '{}', 250, 'MONTHLY', '7 Günlük Maraton', '7-Day Marathon'),
    (md5('gezgin-challenge:NEW_CITIES')::uuid, 'NEW_CITIES', 'NEW_CITIES', 2,
        '{}', 150, 'MONTHLY', 'Yeni Şehirler', 'New Cities'),
    (md5('gezgin-challenge:NATURE_EXPLORER')::uuid, 'NATURE_EXPLORER', 'CATEGORY_DISTINCT_PLACES', 3,
        '{"categories": ["NATURAL_SITE", "PARK"]}', 100, 'MONTHLY', 'Doğa Kaşifi', 'Nature Explorer'),
    (md5('gezgin-challenge:MONTHLY_20')::uuid, 'MONTHLY_20', 'TOTAL_CHECKINS', 20,
        '{}', 200, 'MONTHLY', 'Aylık 20 Check-in', '20 Check-ins This Month')
ON CONFLICT (code) DO NOTHING;
