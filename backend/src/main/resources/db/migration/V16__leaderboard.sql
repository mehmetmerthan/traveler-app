-- P5-05: leaderboards and the monthly close (BR-10, BR-11).

-- The frozen global ranking of a finalized month (BR-11.2). Written only by the monthly close, in the transaction that inserts
-- the `monthly_close` marker, so the entries of a month exist exactly when the month is closed. `rank` is the dense position
-- 1..n over the users that were ranked (BR-10.4, BR-10.5; suspended users are not ranked, BR-10.7), `last_changed_at` is the
-- tie-break time of the user's monthly row at the freeze (BR-10.4).
-- `user_id` is deliberately NOT a foreign key: BR-16.11 keeps the row (rank and points) with the reference cleared, which the
-- points eraser does explicitly, and a foreign key would make the close (which inserts many entries while it holds the month's
-- row locks) take a key-share lock on every ranked account, the opposite order of an account deletion (account row, then the
-- monthly rows). See DATA_MODEL section 10 "Leaderboards and the monthly close".
CREATE TABLE monthly_leaderboard_entry (
    month           CHAR(7)     NOT NULL REFERENCES monthly_close (month) ON DELETE CASCADE,
    rank            INTEGER     NOT NULL CHECK (rank >= 1),
    user_id         UUID,
    points          INTEGER     NOT NULL CHECK (points > 0),
    last_changed_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (month, rank)
);
-- The account eraser clears the reference with one indexed update.
CREATE INDEX ix_monthly_leaderboard_entry_user ON monthly_leaderboard_entry (user_id) WHERE user_id IS NOT NULL;

-- The all-time leaderboard (BR-10.3, BR-10.4): highest total first, earlier first, lower id first. Users without points are not
-- ranked, so they are not in the index. A statistics row that has points but no time (test data, never the engine) sorts first;
-- the expression is the one the query orders by, so the index serves it.
CREATE INDEX ix_user_stats_rank ON user_stats (total_points DESC, (COALESCE(points_last_changed_at, to_timestamp(0))), user_id)
    WHERE total_points > 0;
