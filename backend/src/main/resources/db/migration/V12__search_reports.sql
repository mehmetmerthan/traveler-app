-- Search, explore and reports (P4-05, DATA_MODEL sections 2 and 7, BR-19, BR-20).

-- The folded form of a text for matching (BR-19.1, BR-19.3): the SQL twin of com.gezgin.common.text.TextFolding.fold, so that
-- stored names can be matched without a maintained search column. I, the dotted capital I, the dotless i and i all become i;
-- sharp s, o-slash, d-stroke and l-stroke get their plain forms; combining accents are dropped after canonical decomposition;
-- the result is lower case with inner whitespace collapsed to one space and trimmed. A test compares both on many inputs.
CREATE FUNCTION gezgin_fold(input TEXT) RETURNS TEXT
    LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
    AS $$
        SELECT btrim(regexp_replace(lower(regexp_replace(
                   normalize(replace(translate(input, 'İIıøØđĐłŁ', 'iiioo' || 'dd' || 'll'), 'ß', 'ss'), NFD),
                   '[\u0300-\u036f]', '', 'g')), '\s+', ' ', 'g'))
    $$;

-- Popular places (BR-19.4) are counted from the check-ins of the last 30 days (not from place.checkin_count_30d, which a
-- rolling window would need a job to keep right): scoring-eligible, not deleted. A partial index keeps the range scan small.
CREATE INDEX ix_checkin_popular ON checkin (created_at, place_id) WHERE deleted_at IS NULL AND scoring_eligible;

-- Reports (BR-20.1, BR-20.2, DATA_MODEL section 7). target_id is the id of the user, check-in, comment or photo (the media id);
-- it has no foreign key because it points to one of four tables. subject_user_id is the owner of the reported content (the
-- reported user itself for USER), so a report disappears with the account it is about (DATA_MODEL section 9).
CREATE TABLE report (
    id              UUID         PRIMARY KEY,
    reporter_id     UUID         NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    subject_user_id UUID         NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    target_type     VARCHAR(10)  NOT NULL CHECK (target_type IN ('USER', 'CHECKIN', 'COMMENT', 'PHOTO')),
    target_id       UUID         NOT NULL,
    reason          VARCHAR(16)  NOT NULL CHECK (reason IN ('SPAM', 'INAPPROPRIATE', 'HARASSMENT', 'FAKE', 'OTHER')),
    note            VARCHAR(500),
    status          VARCHAR(10)  NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'ACTIONED', 'DISMISSED')),
    resolved_by     UUID         REFERENCES user_account (id) ON DELETE SET NULL,
    resolved_at     TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_report_resolution CHECK (
        (status = 'OPEN' AND resolved_at IS NULL AND resolved_by IS NULL)
        OR (status <> 'OPEN' AND resolved_at IS NOT NULL))
);

-- BR-20.1: one OPEN report per (reporter, target), whatever the number of racing requests. A resolved report does not count.
CREATE UNIQUE INDEX uq_report_open ON report (reporter_id, target_type, target_id) WHERE status = 'OPEN';
-- The report rate limit (the reports of one reporter in the last hour).
CREATE INDEX ix_report_reporter_created ON report (reporter_id, created_at DESC);
-- The admin list (P6-01): by state, newest first.
CREATE INDEX ix_report_status_created ON report (status, created_at DESC, id DESC);
-- Every report about one target, and the reports about one user's content (erasure also goes through the cascade).
CREATE INDEX ix_report_target ON report (target_type, target_id);
CREATE INDEX ix_report_subject ON report (subject_user_id);
