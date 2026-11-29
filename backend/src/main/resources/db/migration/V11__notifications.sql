-- Notifications, device push tokens and the like-notification memory (DATA_MODEL section 5, BR-14.2, BR-15, P4-04).

-- One in-app notification. References are plain columns, one per kind, instead of a type/id pair and a json blob:
-- the check-in and the comment are foreign keys with ON DELETE CASCADE (an erased account takes them along); the badge
-- and the challenge ids have no foreign key yet because their tables arrive in Phase 5, which adds the constraints.
-- A soft-deleted check-in or comment keeps its row; the read queries leave such notifications out.
CREATE TABLE notification (
    id           UUID        PRIMARY KEY,
    recipient_id UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    type         VARCHAR(32) NOT NULL,
    actor_id     UUID REFERENCES user_account (id) ON DELETE CASCADE,
    checkin_id   UUID REFERENCES checkin (id) ON DELETE CASCADE,
    comment_id   UUID REFERENCES comment (id) ON DELETE CASCADE,
    badge_id     UUID,
    challenge_id UUID,
    month        CHAR(7),
    created_at   TIMESTAMPTZ NOT NULL,
    read_at      TIMESTAMPTZ,
    CONSTRAINT ck_notification_type CHECK (type IN ('NEW_FOLLOWER', 'FOLLOW_REQUEST', 'FOLLOW_REQUEST_ACCEPTED',
        'CHECKIN_LIKED', 'CHECKIN_COMMENTED', 'BADGE_EARNED', 'CHALLENGE_COMPLETED', 'MONTHLY_CHAMPION')),
    CONSTRAINT ck_notification_not_self CHECK (actor_id IS NULL OR actor_id <> recipient_id)
);
-- The list, newest first with the keyset (created_at, id), and the unread count and unread lookups.
CREATE INDEX ix_notification_recipient ON notification (recipient_id, created_at DESC, id DESC);
CREATE INDEX ix_notification_recipient_unread ON notification (recipient_id) WHERE read_at IS NULL;
-- "notifications caused by this user" (account deletion) and the like removal of an unlike.
CREATE INDEX ix_notification_actor ON notification (actor_id) WHERE actor_id IS NOT NULL;
CREATE INDEX ix_notification_checkin ON notification (checkin_id) WHERE checkin_id IS NOT NULL;
CREATE INDEX ix_notification_comment ON notification (comment_id) WHERE comment_id IS NOT NULL;

-- When a like last produced a CHECKIN_LIKED notification (BR-14.2). An unlike deletes the like row, so the rule "a re-like
-- within 24 hours does not notify again" needs a memory of its own. One row per (check-in, liker).
CREATE TABLE checkin_like_notice (
    checkin_id  UUID        NOT NULL REFERENCES checkin (id) ON DELETE CASCADE,
    liker_id    UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    notified_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (checkin_id, liker_id)
);
CREATE INDEX ix_checkin_like_notice_liker ON checkin_like_notice (liker_id);

-- A device push token (BR-15.6). The token is the key: one device belongs to one account at a time, and registering it
-- again from another account moves it. session_family_id is the session (the sid claim) that registered it; revoking
-- that session removes the token (BR-16.9). It has no foreign key because a family id is not unique in user_session.
CREATE TABLE push_token (
    token             VARCHAR(255) PRIMARY KEY,
    user_id           UUID         NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    platform          VARCHAR(16)  NOT NULL,
    session_family_id UUID,
    created_at        TIMESTAMPTZ  NOT NULL,
    updated_at        TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_push_token_platform CHECK (platform IN ('IOS', 'ANDROID'))
);
CREATE INDEX ix_push_token_user ON push_token (user_id);
CREATE INDEX ix_push_token_family ON push_token (session_family_id) WHERE session_family_id IS NOT NULL;
