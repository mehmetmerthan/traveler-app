package com.gezgin.identity;

import com.gezgin.common.admin.AdminChange;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.graphql.TimeIdCursor;
import com.gezgin.common.text.TextFolding;
import com.gezgin.identity.IdentityRepository.AccountRecord;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admin face of accounts (BR-20.3, ADM-1): a paged list with search, suspension and the account counts of the usage
 * statistics. The caller (the admin module) checks the role and writes the audit row.
 *
 * <p>Suspension (BR-12.10, D-047): the account row is locked {@code FOR NO KEY UPDATE} (step 3 of the lock order),
 * {@code suspended_at} is set and every session is revoked, which also removes the push tokens (event
 * {@link SessionsRevoked}), all in one transaction. From then on the access token and the refresh token fail, sign-in answers
 * {@code ACCOUNT_SUSPENDED}, and the visibility policy hides the user everywhere. Follows and the user's content are left as
 * they are, so unsuspending restores everything. An administrator account cannot be suspended (so nobody, the caller included,
 * can lock the last administrator out).
 */
@Service
public class AccountAdmin {

    /** One row of the admin user list. */
    public record AdminUserRow(UUID id, String username, String email, String firstName, String lastName, Role role,
            boolean verified, boolean suspended, Instant suspendedAt, Instant createdAt, int checkInsCount,
            int followersCount, int followingCount, int badgesCount, long totalPoints) {}

    /** A page of the user list. */
    public record UserPage(List<AdminUserRow> rows, boolean hasNext) {}

    /** The account figures of the usage statistics for one window {@code [from, to)}. */
    public record AccountCounts(long total, long verified, long suspended, long newInPeriod) {}

    private static final String SELECT = """
            SELECT a.id, a.username, a.email, p.first_name, p.last_name, a.role, a.email_verified_at, a.suspended_at,
                   a.created_at, s.checkin_count, s.follower_count, s.following_count, s.badge_count, s.total_points
            FROM user_account a JOIN user_profile p ON p.user_id = a.id JOIN user_stats s ON s.user_id = a.id
            """;

    private static final RowMapper<AdminUserRow> ROW = AccountAdmin::row;

    private final JdbcClient jdbc;
    private final IdentityRepository repository;
    private final SessionService sessions;
    private final Clock clock;

    AccountAdmin(JdbcClient jdbc, IdentityRepository repository, SessionService sessions, Clock clock) {
        this.jdbc = jdbc;
        this.repository = repository;
        this.sessions = sessions;
        this.clock = clock;
    }

    private static AdminUserRow row(ResultSet rs, int n) throws SQLException {
        OffsetDateTime suspended = rs.getObject("suspended_at", OffsetDateTime.class);
        return new AdminUserRow(rs.getObject("id", UUID.class), rs.getString("username"), rs.getString("email"),
                rs.getString("first_name"), rs.getString("last_name"), Role.valueOf(rs.getString("role")),
                rs.getObject("email_verified_at", OffsetDateTime.class) != null, suspended != null,
                suspended == null ? null : suspended.toInstant(),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(), rs.getInt("checkin_count"),
                rs.getInt("follower_count"), rs.getInt("following_count"), rs.getInt("badge_count"),
                rs.getLong("total_points"));
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    /**
     * The users, newest account first. {@code search} matches the username, the email and the names with Turkish folding
     * ({@code gezgin_fold}); {@code suspended} and {@code unverified} filter when not null (true: only those; false: only the
     * others).
     *
     * @param after the cursor of the last row of the previous page, or null
     * @param limit the page size; one more row is read to know whether another page exists
     */
    @Transactional(readOnly = true)
    public UserPage list(String search, Boolean suspended, Boolean unverified, TimeIdCursor after, int limit) {
        StringBuilder where = new StringBuilder(" WHERE TRUE");
        if (suspended != null) {
            where.append(suspended ? " AND a.suspended_at IS NOT NULL" : " AND a.suspended_at IS NULL");
        }
        if (unverified != null) {
            where.append(unverified ? " AND a.email_verified_at IS NULL" : " AND a.email_verified_at IS NOT NULL");
        }
        String term = search == null ? "" : TextFolding.fold(search);
        if (!term.isEmpty()) {
            where.append(" AND (gezgin_fold(a.username) LIKE :like OR gezgin_fold(a.email) LIKE :like"
                    + " OR gezgin_fold(p.first_name) LIKE :like OR gezgin_fold(p.last_name) LIKE :like"
                    + " OR gezgin_fold(p.first_name || ' ' || p.last_name) LIKE :like)");
        }
        if (after != null) {
            where.append(" AND (a.created_at, a.id) < (:afterTime, :afterId)");
        }
        StatementSpec spec = jdbc.sql(SELECT + where + " ORDER BY a.created_at DESC, a.id DESC LIMIT :limit")
                .param("limit", limit + 1);
        if (!term.isEmpty()) {
            spec = spec.param("like", "%" + TextFolding.escapeLike(term) + "%");
        }
        if (after != null) {
            spec = spec.param("afterTime", utc(after.time())).param("afterId", after.id());
        }
        List<AdminUserRow> rows = new ArrayList<>(spec.query(ROW).list());
        boolean hasNext = rows.size() > limit;
        return new UserPage(hasNext ? rows.subList(0, limit) : rows, hasNext);
    }

    /** One user, or empty. */
    @Transactional(readOnly = true)
    public Optional<AdminUserRow> find(UUID userId) {
        return jdbc.sql(SELECT + " WHERE a.id = :id").param("id", userId).query(ROW).optional();
    }

    /**
     * Suspends the account (BR-12.10). Repeating it changes nothing but still revokes any session created meanwhile.
     *
     * @throws NotFoundException for an unknown user
     * @throws ValidationFailedException {@code userId/AdminAccount} for an administrator account
     */
    @Transactional
    public AdminChange<AdminUserRow> suspend(UUID userId) {
        AccountRecord account = lock(userId);
        Instant now = clock.instant();
        AdminUserRow before = find(userId).orElseThrow();
        if (!account.suspended()) {
            repository.setSuspended(userId, now, now);
        }
        sessions.revokeAll(userId);
        return change(userId, before);
    }

    /** Lifts the suspension. Every session still live (one created during the suspension) is revoked: the user signs in again. */
    @Transactional
    public AdminChange<AdminUserRow> unsuspend(UUID userId) {
        AccountRecord account = lock(userId);
        AdminUserRow before = find(userId).orElseThrow();
        if (account.suspended()) {
            repository.setSuspended(userId, null, clock.instant());
            // No session outlives a suspension: one created while the account was suspended is revoked now. Only when the
            // account really was suspended (decided under the row lock): lifting nothing must not sign a user out.
            sessions.revokeAll(userId);
        }
        return change(userId, before);
    }

    private AccountRecord lock(UUID userId) {
        AccountRecord account = repository.lockAccountForChange(userId)
                .orElseThrow(() -> new NotFoundException("No such user"));
        if (account.role() == Role.ADMIN) {
            throw new ValidationFailedException("userId", "AdminAccount");
        }
        return account;
    }

    private AdminChange<AdminUserRow> change(UUID userId, AdminUserRow before) {
        AdminUserRow after = find(userId).orElseThrow();
        return AdminChange.update(userId, null, snapshot(before), snapshot(after), after);
    }

    private static Map<String, Object> snapshot(AdminUserRow row) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("suspended", row.suspended());
        return snapshot;
    }

    /** The account figures of a window (ADM-8): totals, and the accounts created in {@code [from, to)}. */
    @Transactional(readOnly = true)
    public AccountCounts counts(Instant from, Instant to) {
        return jdbc.sql("""
                SELECT count(*) AS total, count(email_verified_at) AS verified, count(suspended_at) AS suspended,
                       count(*) FILTER (WHERE created_at >= :from AND created_at < :to) AS new_in_period
                FROM user_account""")
                .param("from", utc(from)).param("to", utc(to))
                .query((rs, n) -> new AccountCounts(rs.getLong("total"), rs.getLong("verified"), rs.getLong("suspended"),
                        rs.getLong("new_in_period")))
                .single();
    }

    /**
     * The number of <em>active</em> accounts in {@code [from, to)} (ADM-8, recorded in API_CONTRACT): an account that started or
     * refreshed a session (every sign-in and every refresh inserts a {@code user_session} row) or created a check-in that still
     * exists in the window. This statistic is the one place identity reads the check-in table (a read model of an aggregate
     * count, ARCHITECTURE section 10); both branches are range scans over an index on {@code created_at}.
     */
    @Transactional(readOnly = true)
    public long activeUsers(Instant from, Instant to) {
        return jdbc.sql(ACTIVE_USERS).param("from", utc(from)).param("to", utc(to)).query(Long.class).single();
    }

    /** The statement of {@link #activeUsers}, also checked with EXPLAIN by a test. */
    public static final String ACTIVE_USERS = """
            SELECT count(*) FROM (
                SELECT user_id FROM user_session WHERE created_at >= :from AND created_at < :to
                UNION
                SELECT user_id FROM checkin WHERE created_at >= :from AND created_at < :to AND deleted_at IS NULL
            ) active""";
}
