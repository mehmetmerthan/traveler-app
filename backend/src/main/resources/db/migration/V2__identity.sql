-- Identity (DATA_MODEL section 1, BR-16): accounts, profiles, statistics, emailed codes and sessions.

CREATE TABLE user_account (
    id                UUID PRIMARY KEY,
    email             VARCHAR(254) NOT NULL,
    username          VARCHAR(20)  NOT NULL,
    password_hash     VARCHAR(255) NOT NULL,
    role              VARCHAR(10)  NOT NULL DEFAULT 'USER' CHECK (role IN ('USER', 'ADMIN')),
    email_verified_at TIMESTAMPTZ,
    suspended_at      TIMESTAMPTZ,
    created_at        TIMESTAMPTZ  NOT NULL,
    updated_at        TIMESTAMPTZ  NOT NULL
);

-- The final guard against duplicate registrations, including concurrent ones (BR-16.2, BR-16.3).
CREATE UNIQUE INDEX uq_user_account_email ON user_account (lower(email));
CREATE UNIQUE INDEX uq_user_account_username ON user_account (lower(username));

CREATE TABLE user_profile (
    user_id    UUID PRIMARY KEY REFERENCES user_account (id) ON DELETE CASCADE,
    first_name VARCHAR(50) NOT NULL,
    last_name  VARCHAR(50) NOT NULL,
    language   VARCHAR(2)  NOT NULL CHECK (language IN ('TR', 'EN')),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE user_stats (
    user_id                   UUID PRIMARY KEY REFERENCES user_account (id) ON DELETE CASCADE,
    total_points              BIGINT NOT NULL DEFAULT 0,
    points_last_changed_at    TIMESTAMPTZ,
    checkin_count             INTEGER NOT NULL DEFAULT 0,
    unique_place_count        INTEGER NOT NULL DEFAULT 0,
    city_count                INTEGER NOT NULL DEFAULT 0,
    country_count             INTEGER NOT NULL DEFAULT 0,
    badge_count               INTEGER NOT NULL DEFAULT 0,
    follower_count            INTEGER NOT NULL DEFAULT 0,
    following_count           INTEGER NOT NULL DEFAULT 0,
    challenge_completed_count INTEGER NOT NULL DEFAULT 0
);

-- One row per (user, purpose): issuing a new code replaces the previous one (BR-16.6).
CREATE TABLE verification_code (
    id           UUID PRIMARY KEY,
    user_id      UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    purpose      VARCHAR(20) NOT NULL CHECK (purpose IN ('EMAIL_VERIFY', 'PASSWORD_RESET')),
    code_hash    VARCHAR(64) NOT NULL,
    expires_at   TIMESTAMPTZ NOT NULL,
    attempts     INTEGER     NOT NULL DEFAULT 0,
    consumed_at  TIMESTAMPTZ,
    last_sent_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_verification_code_user_purpose UNIQUE (user_id, purpose)
);

-- One row per refresh token generation. Rows of one sign-in share family_id, which is the session id
-- carried in access tokens (D-047). Rotation marks the old row rotated and inserts the next one.
CREATE TABLE user_session (
    id                 UUID PRIMARY KEY,
    user_id            UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    family_id          UUID        NOT NULL,
    refresh_token_hash VARCHAR(64) NOT NULL,
    device_label       VARCHAR(100),
    platform           VARCHAR(10) CHECK (platform IN ('IOS', 'ANDROID')),
    push_token         VARCHAR(512),
    created_at         TIMESTAMPTZ NOT NULL,
    last_used_at       TIMESTAMPTZ NOT NULL,
    expires_at         TIMESTAMPTZ NOT NULL,
    rotated_at         TIMESTAMPTZ,
    revoked_at         TIMESTAMPTZ,
    CONSTRAINT uq_user_session_refresh_hash UNIQUE (refresh_token_hash)
);

CREATE INDEX ix_user_session_user ON user_session (user_id);
-- Per-request session check (D-047) and family revocation.
CREATE INDEX ix_user_session_family ON user_session (family_id);

ALTER TABLE app_config
    ADD CONSTRAINT fk_app_config_updated_by FOREIGN KEY (updated_by) REFERENCES user_account (id) ON DELETE SET NULL;
