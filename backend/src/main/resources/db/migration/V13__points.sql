-- P5-02: the points engine (BR-4, BR-6.3, BR-6.4, SEED_CATALOG section 2).

-- The amounts of the rules that have a fixed value (BR-4.1). CHALLENGE_COMPLETED (the amount is defined on the challenge)
-- and REVERSAL (the negative of what it takes back) have no row. Admin-editable later (P6-01); code never hard-codes them.
CREATE TABLE point_rule (
    code   VARCHAR(30) PRIMARY KEY CHECK (code IN ('CHECKIN_BASE', 'CHECKIN_WITH_PHOTO', 'FIRST_VISIT_PLACE',
                                                    'FIRST_VISIT_CITY', 'FIRST_VISIT_COUNTRY', 'BADGE_STANDARD',
                                                    'BADGE_SPECIAL')),
    amount INTEGER NOT NULL CHECK (amount >= 0)
);

INSERT INTO point_rule (code, amount) VALUES
    ('CHECKIN_BASE', 10),
    ('FIRST_VISIT_PLACE', 15),
    ('CHECKIN_WITH_PHOTO', 5),
    ('FIRST_VISIT_CITY', 50),
    ('FIRST_VISIT_COUNTRY', 100),
    ('BADGE_STANDARD', 50),
    ('BADGE_SPECIAL', 100)
ON CONFLICT (code) DO NOTHING;

-- The ledger (BR-4.2): append-only, one row per change. `source_id` is text because some sources are pairs without an id
-- of their own (see DATA_MODEL section 10). `affects_month` is the monthly total the row changed: the month of an award,
-- the month of the original award for a reversal whose month was still open, NULL for a reversal of a finalized month
-- (BR-6.4), so user_monthly_points always equals the sum of the rows grouped by `affects_month`.
CREATE TABLE point_transaction (
    id            UUID PRIMARY KEY,
    user_id       UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    amount        INTEGER     NOT NULL CHECK (amount <> 0),
    reason        VARCHAR(30) NOT NULL CHECK (reason IN ('CHECKIN_BASE', 'CHECKIN_WITH_PHOTO', 'FIRST_VISIT_PLACE',
                                                         'FIRST_VISIT_CITY', 'FIRST_VISIT_COUNTRY', 'BADGE_STANDARD',
                                                         'BADGE_SPECIAL', 'CHALLENGE_COMPLETED', 'REVERSAL')),
    source_type   VARCHAR(20) NOT NULL CHECK (source_type IN ('CHECKIN', 'PLACE', 'CITY', 'COUNTRY', 'EARNED_BADGE',
                                                              'USER_CHALLENGE', 'REVERSAL')),
    source_id     VARCHAR(200) NOT NULL CHECK (btrim(source_id) <> ''),
    month         CHAR(7)     NOT NULL CHECK (month ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    affects_month CHAR(7) CHECK (affects_month ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    reverses_id   UUID REFERENCES point_transaction (id) ON DELETE CASCADE,
    created_at    TIMESTAMPTZ NOT NULL,
    -- BR-4.3: awarding twice for the same source is impossible at the database level.
    CONSTRAINT uq_point_transaction_source UNIQUE (user_id, reason, source_type, source_id),
    CONSTRAINT ck_point_transaction_reversal CHECK ((reason = 'REVERSAL') = (reverses_id IS NOT NULL)
                                                    AND (reason = 'REVERSAL') = (amount < 0)
                                                    AND (reason = 'REVERSAL') = (source_type = 'REVERSAL'))
);

-- A transaction can be reversed once (a reversal is also keyed by (user, REVERSAL, REVERSAL, reversed id)).
CREATE UNIQUE INDEX uq_point_transaction_reverses ON point_transaction (reverses_id) WHERE reverses_id IS NOT NULL;
-- The history (newest first, keyset) and the lookups of a check-in's awards and of a pair's awards.
CREATE INDEX ix_point_transaction_user_created ON point_transaction (user_id, created_at DESC, id DESC);
CREATE INDEX ix_point_transaction_checkin ON point_transaction (user_id, source_id) WHERE source_type = 'CHECKIN';

-- Monthly points (BR-4.7); `last_changed_at` is the tie-break of BR-10.4.
CREATE TABLE user_monthly_points (
    user_id         UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    month           CHAR(7)     NOT NULL CHECK (month ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    points          INTEGER     NOT NULL CHECK (points >= 0),
    last_changed_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (user_id, month)
);
-- The leaderboard of a month (P5-05): highest first, earlier first, lower id first.
CREATE INDEX ix_user_monthly_points_rank ON user_monthly_points (month, points DESC, last_changed_at, user_id);

-- A finalized month (BR-11.3): written by the monthly close (P5-05), read by reversals (BR-6.4). One row per month.
CREATE TABLE monthly_close (
    month        CHAR(7)     PRIMARY KEY CHECK (month ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    finalized_at TIMESTAMPTZ NOT NULL
);

ALTER TABLE user_stats ADD CONSTRAINT ck_user_stats_points CHECK (total_points >= 0);
