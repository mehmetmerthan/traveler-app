-- Likes and comments (DATA_MODEL section 4, P4-03, BR-14). Both belong to a check-in and to a user account and cascade
-- with either; the account eraser removes the user's rows explicitly first so that the counters on the check-ins of other
-- users are corrected in the same operation. A soft-deleted check-in (BR-6.2) keeps its rows, which no read reaches (BR-6.7).

-- A like. The primary key makes a duplicate impossible, however many requests race (BR-14.1, BR-22.2).
CREATE TABLE checkin_like (
    user_id    UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    checkin_id UUID        NOT NULL REFERENCES checkin (id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (user_id, checkin_id)
);
-- "Who liked this check-in, most recent first" (the keyset order of the likers list).
CREATE INDEX ix_checkin_like_checkin ON checkin_like (checkin_id, created_at DESC, user_id DESC);

-- A comment. It is soft-deleted (deleted_at) so that deleting twice stays a success for the author and the owner (BR-14.5)
-- and the spam limits keep counting it (BR-14.4); only live rows are listed and counted in checkin.comment_count.
CREATE TABLE comment (
    id         UUID        PRIMARY KEY,
    checkin_id UUID        NOT NULL REFERENCES checkin (id) ON DELETE CASCADE,
    author_id  UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    body       TEXT        NOT NULL CHECK (btrim(body) <> ''),
    created_at TIMESTAMPTZ NOT NULL,
    deleted_at TIMESTAMPTZ
);
-- The comments of a check-in, oldest first (the keyset order of the list).
CREATE INDEX ix_comment_checkin ON comment (checkin_id, created_at, id) WHERE deleted_at IS NULL;
-- The spam limits of one author (rate per minute, same text on one check-in) and the author's erasure.
CREATE INDEX ix_comment_author ON comment (author_id, created_at DESC);
