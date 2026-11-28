-- Settings storage (DATA_MODEL sections 1 and 7): notification preference overrides and feedback.

-- Only overrides are stored: a missing row means push delivery is on (SEED_CATALOG section 6, BR-15.5).
CREATE TABLE notification_preference (
    user_id      UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    type         VARCHAR(32) NOT NULL CHECK (type IN
                     ('NEW_FOLLOWER', 'FOLLOW_REQUEST', 'FOLLOW_REQUEST_ACCEPTED', 'CHECKIN_LIKED',
                      'CHECKIN_COMMENTED', 'BADGE_EARNED', 'CHALLENGE_COMPLETED', 'MONTHLY_CHAMPION')),
    push_enabled BOOLEAN     NOT NULL,
    updated_at   TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (user_id, type)
);

-- Feedback from Settings (BR-20.5). It is free text written by the user, so it is erased with the account.
CREATE TABLE feedback (
    id          UUID PRIMARY KEY,
    user_id     UUID         NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    body        VARCHAR(2000) NOT NULL,
    app_version VARCHAR(32)  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL
);

CREATE INDEX ix_feedback_created ON feedback (created_at DESC);
CREATE INDEX ix_feedback_user ON feedback (user_id);
