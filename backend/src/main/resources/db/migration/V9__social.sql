-- Follows, follow requests and blocks (DATA_MODEL section 4, BR-12, P4-02). Every row belongs to two accounts and
-- cascades with either (the social account eraser removes them explicitly first so that the counters of the other
-- user are corrected in the same operation).

-- An approved follow. The primary key makes a duplicate impossible, however many requests race (BR-22.2).
CREATE TABLE user_follow (
    follower_id UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    followee_id UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (follower_id, followee_id),
    CONSTRAINT ck_user_follow_not_self CHECK (follower_id <> followee_id)
);
-- "followers of X, newest first" and "who X follows, newest first" (the keyset order of the lists).
CREATE INDEX ix_user_follow_followee ON user_follow (followee_id, created_at DESC, follower_id DESC);
CREATE INDEX ix_user_follow_follower ON user_follow (follower_id, created_at DESC, followee_id DESC);

-- A pending request to follow a private account (BR-12.3). It never coexists with a follow of the same pair: the
-- operations that create a follow delete the request in the same transaction, under the account locks.
CREATE TABLE follow_request (
    requester_id UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    target_id    UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    created_at   TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (requester_id, target_id),
    CONSTRAINT ck_follow_request_not_self CHECK (requester_id <> target_id)
);
CREATE INDEX ix_follow_request_target ON follow_request (target_id, created_at DESC, requester_id DESC);

-- A block (BR-12.9). Both directions may exist at once; each row belongs to its blocker.
CREATE TABLE user_block (
    blocker_id UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    blocked_id UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (blocker_id, blocked_id),
    CONSTRAINT ck_user_block_not_self CHECK (blocker_id <> blocked_id)
);
-- "who blocked X" (the visibility lookups) and "whom X blocked, newest first" (the blocked list).
CREATE INDEX ix_user_block_blocked ON user_block (blocked_id, blocker_id);
CREATE INDEX ix_user_block_blocker ON user_block (blocker_id, created_at DESC, blocked_id DESC);

-- The follow counters are maintained with atomic increments in the transaction of the change; a negative value would
-- mean a bug, so it fails loudly instead of being stored.
ALTER TABLE user_stats
    ADD CONSTRAINT ck_user_stats_follow_counts CHECK (follower_count >= 0 AND following_count >= 0);
