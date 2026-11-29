package com.gezgin.identity;

import com.gezgin.common.i18n.Language;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** SQL access to the identity tables. Every statement is parameterized; timestamps are UTC instants. */
@Repository
class IdentityRepository {

    /** An account joined with its profile. */
    record AccountRecord(
            UUID id,
            String email,
            String username,
            String passwordHash,
            Role role,
            Instant emailVerifiedAt,
            Instant suspendedAt,
            Instant createdAt,
            String firstName,
            String lastName,
            Language language) {

        boolean verified() {
            return emailVerifiedAt != null;
        }

        boolean suspended() {
            return suspendedAt != null;
        }
    }

    /** The row of {@code verification_code}. */
    record CodeRecord(UUID id, UUID userId, String codeHash, Instant expiresAt, int attempts, Instant consumedAt) {}

    /** One refresh token generation of a session family. */
    record SessionRecord(
            UUID id,
            UUID userId,
            UUID familyId,
            String deviceLabel,
            DevicePlatform platform,
            String pushToken,
            Instant expiresAt,
            Instant rotatedAt,
            Instant revokedAt) {}

    private static final String ACCOUNT_SELECT = """
            SELECT a.id, a.email, a.username, a.password_hash, a.role, a.email_verified_at, a.suspended_at,
                   a.created_at, p.first_name, p.last_name, p.language
            FROM user_account a JOIN user_profile p ON p.user_id = a.id
            """;

    private static final RowMapper<AccountRecord> ACCOUNT = (rs, n) -> new AccountRecord(
            rs.getObject("id", UUID.class),
            rs.getString("email"),
            rs.getString("username"),
            rs.getString("password_hash"),
            Role.valueOf(rs.getString("role")),
            instant(rs, "email_verified_at"),
            instant(rs, "suspended_at"),
            instant(rs, "created_at"),
            rs.getString("first_name"),
            rs.getString("last_name"),
            Language.valueOf(rs.getString("language")));

    private static final RowMapper<CodeRecord> CODE = (rs, n) -> new CodeRecord(
            rs.getObject("id", UUID.class),
            rs.getObject("user_id", UUID.class),
            rs.getString("code_hash"),
            instant(rs, "expires_at"),
            rs.getInt("attempts"),
            instant(rs, "consumed_at"));

    private static final RowMapper<SessionRecord> SESSION = (rs, n) -> new SessionRecord(
            rs.getObject("id", UUID.class),
            rs.getObject("user_id", UUID.class),
            rs.getObject("family_id", UUID.class),
            rs.getString("device_label"),
            rs.getString("platform") == null ? null : DevicePlatform.valueOf(rs.getString("platform")),
            rs.getString("push_token"),
            instant(rs, "expires_at"),
            instant(rs, "rotated_at"),
            instant(rs, "revoked_at"));

    private final JdbcClient jdbc;

    IdentityRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    static OffsetDateTime timestamp(Instant instant) {
        return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    // ---- accounts -------------------------------------------------------------------------

    Optional<AccountRecord> findAccountById(UUID id) {
        return jdbc.sql(ACCOUNT_SELECT + " WHERE a.id = :id").param("id", id).query(ACCOUNT).optional();
    }

    Optional<AccountRecord> findAccountByEmail(String normalizedEmail) {
        return jdbc.sql(ACCOUNT_SELECT + " WHERE lower(a.email) = :email")
                .param("email", normalizedEmail).query(ACCOUNT).optional();
    }

    Optional<AccountRecord> findAccountByUsername(String normalizedUsername) {
        return jdbc.sql(ACCOUNT_SELECT + " WHERE lower(a.username) = :username")
                .param("username", normalizedUsername).query(ACCOUNT).optional();
    }

    /** Locks the account row until the end of the transaction. */
    Optional<AccountRecord> lockAccount(UUID id) {
        return jdbc.sql(ACCOUNT_SELECT + " WHERE a.id = :id FOR UPDATE OF a").param("id", id)
                .query(ACCOUNT).optional();
    }

    boolean emailExists(String normalizedEmail) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM user_account WHERE lower(email) = :email)")
                .param("email", normalizedEmail).query(Boolean.class).single();
    }

    boolean usernameExists(String normalizedUsername) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM user_account WHERE lower(username) = :username)")
                .param("username", normalizedUsername).query(Boolean.class).single();
    }

    /** Inserts the account, its profile and its zeroed statistics (BR-16.5); the caller owns the transaction. */
    void insertAccount(UUID id, String email, String username, String passwordHash, Role role,
            Instant verifiedAt, String firstName, String lastName, Language language, Instant now) {
        jdbc.sql("""
                INSERT INTO user_account (id, email, username, password_hash, role, email_verified_at,
                                          created_at, updated_at)
                VALUES (:id, :email, :username, :hash, :role, :verifiedAt, :now, :now)
                """)
                .param("id", id).param("email", email).param("username", username).param("hash", passwordHash)
                .param("role", role.name()).param("verifiedAt", timestamp(verifiedAt), java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                .param("now", timestamp(now)).update();
        jdbc.sql("""
                INSERT INTO user_profile (user_id, first_name, last_name, language, created_at, updated_at)
                VALUES (:id, :first, :last, :language, :now, :now)
                """)
                .param("id", id).param("first", firstName).param("last", lastName)
                .param("language", language.name()).param("now", timestamp(now)).update();
        jdbc.sql("INSERT INTO user_stats (user_id) VALUES (:id)").param("id", id).update();
    }

    void markEmailVerified(UUID userId, Instant now) {
        jdbc.sql("""
                UPDATE user_account SET email_verified_at = COALESCE(email_verified_at, :now), updated_at = :now
                WHERE id = :id
                """).param("id", userId).param("now", timestamp(now)).update();
    }

    void setPasswordHash(UUID userId, String hash, Instant now) {
        jdbc.sql("UPDATE user_account SET password_hash = :hash, updated_at = :now WHERE id = :id")
                .param("id", userId).param("hash", hash).param("now", timestamp(now)).update();
    }

    void setUsername(UUID userId, String normalizedUsername, Instant now) {
        jdbc.sql("UPDATE user_account SET username = :username, updated_at = :now WHERE id = :id")
                .param("id", userId).param("username", normalizedUsername).param("now", timestamp(now)).update();
    }

    void setRole(UUID userId, Role role, Instant now) {
        jdbc.sql("UPDATE user_account SET role = :role, updated_at = :now WHERE id = :id")
                .param("id", userId).param("role", role.name()).param("now", timestamp(now)).update();
    }

    /** Locks the account row {@code FOR NO KEY UPDATE} (step 3 of the lock order) for a change that is not a deletion. */
    Optional<AccountRecord> lockAccountForChange(UUID id) {
        return jdbc.sql(ACCOUNT_SELECT + " WHERE a.id = :id FOR NO KEY UPDATE OF a").param("id", id)
                .query(ACCOUNT).optional();
    }

    void setSuspended(UUID userId, Instant suspendedAt, Instant now) {
        jdbc.sql("UPDATE user_account SET suspended_at = :at, updated_at = :now WHERE id = :id")
                .param("id", userId).param("at", timestamp(suspendedAt)).param("now", timestamp(now)).update();
    }

    void deleteAccount(UUID userId) {
        jdbc.sql("DELETE FROM user_account WHERE id = :id").param("id", userId).update();
    }

    // ---- codes ----------------------------------------------------------------------------

    /** Creates or replaces the single code of (user, purpose): the previous code stops working (BR-16.6). */
    void upsertCode(UUID userId, CodePurpose purpose, String codeHash, Instant expiresAt, Instant now) {
        jdbc.sql("""
                INSERT INTO verification_code (id, user_id, purpose, code_hash, expires_at, attempts, consumed_at,
                                               last_sent_at)
                VALUES (:id, :user, :purpose, :hash, :expires, 0, NULL, :now)
                ON CONFLICT (user_id, purpose) DO UPDATE
                SET code_hash = EXCLUDED.code_hash, expires_at = EXCLUDED.expires_at, attempts = 0,
                    consumed_at = NULL, last_sent_at = EXCLUDED.last_sent_at
                """)
                .param("id", UUID.randomUUID()).param("user", userId).param("purpose", purpose.name())
                .param("hash", codeHash).param("expires", timestamp(expiresAt)).param("now", timestamp(now))
                .update();
    }

    Optional<CodeRecord> lockCode(UUID userId, CodePurpose purpose) {
        return jdbc.sql("""
                SELECT id, user_id, code_hash, expires_at, attempts, consumed_at FROM verification_code
                WHERE user_id = :user AND purpose = :purpose FOR UPDATE
                """).param("user", userId).param("purpose", purpose.name()).query(CODE).optional();
    }

    void incrementCodeAttempts(UUID codeId) {
        jdbc.sql("UPDATE verification_code SET attempts = attempts + 1 WHERE id = :id").param("id", codeId).update();
    }

    void consumeCode(UUID codeId, Instant now) {
        jdbc.sql("UPDATE verification_code SET consumed_at = :now WHERE id = :id")
                .param("id", codeId).param("now", timestamp(now)).update();
    }

    // ---- sessions -------------------------------------------------------------------------

    void insertSession(UUID id, UUID userId, UUID familyId, String refreshHash, String deviceLabel,
            DevicePlatform platform, String pushToken, Instant now, Instant expiresAt) {
        jdbc.sql("""
                INSERT INTO user_session (id, user_id, family_id, refresh_token_hash, device_label, platform,
                                          push_token, created_at, last_used_at, expires_at)
                VALUES (:id, :user, :family, :hash, :label, :platform, :push, :now, :now, :expires)
                """)
                .param("id", id).param("user", userId).param("family", familyId).param("hash", refreshHash)
                .param("label", deviceLabel).param("platform", platform == null ? null : platform.name())
                .param("push", pushToken).param("now", timestamp(now)).param("expires", timestamp(expiresAt))
                .update();
    }

    /** Locks the session row of a refresh token hash until the end of the transaction. */
    Optional<SessionRecord> lockSessionByRefreshHash(String refreshHash) {
        return jdbc.sql("""
                SELECT id, user_id, family_id, device_label, platform, push_token, expires_at, rotated_at, revoked_at
                FROM user_session WHERE refresh_token_hash = :hash FOR UPDATE
                """).param("hash", refreshHash).query(SESSION).optional();
    }

    Optional<SessionRecord> findSessionByRefreshHash(String refreshHash) {
        return jdbc.sql("""
                SELECT id, user_id, family_id, device_label, platform, push_token, expires_at, rotated_at, revoked_at
                FROM user_session WHERE refresh_token_hash = :hash
                """).param("hash", refreshHash).query(SESSION).optional();
    }

    void markRotated(UUID sessionId, Instant now) {
        jdbc.sql("UPDATE user_session SET rotated_at = :now, last_used_at = :now WHERE id = :id")
                .param("id", sessionId).param("now", timestamp(now)).update();
    }

    /** Revokes every generation of the family and removes its push token; returns the rows changed. */
    int revokeFamily(UUID familyId, Instant now) {
        return jdbc.sql("""
                UPDATE user_session SET revoked_at = COALESCE(revoked_at, :now), push_token = NULL
                WHERE family_id = :family
                """).param("family", familyId).param("now", timestamp(now)).update();
    }

    /** Revokes every live session of the user except the family {@code keepFamily}. */
    int revokeUserSessionsExcept(UUID userId, UUID keepFamily, Instant now) {
        return jdbc.sql("""
                UPDATE user_session SET revoked_at = COALESCE(revoked_at, :now), push_token = NULL
                WHERE user_id = :user AND revoked_at IS NULL AND family_id <> :keep
                """).param("user", userId).param("keep", keepFamily).param("now", timestamp(now)).update();
    }

    /** Revokes every live session of the user. */
    int revokeAllUserSessions(UUID userId, Instant now) {
        return jdbc.sql("""
                UPDATE user_session SET revoked_at = COALESCE(revoked_at, :now), push_token = NULL
                WHERE user_id = :user AND revoked_at IS NULL
                """).param("user", userId).param("now", timestamp(now)).update();
    }

    /** The per-request check of D-047: the role of a verified, active account with a live session. */
    Optional<String> activeRole(UUID userId, UUID familyId) {
        return jdbc.sql("""
                SELECT a.role FROM user_account a
                WHERE a.id = :user AND a.email_verified_at IS NOT NULL AND a.suspended_at IS NULL
                  AND EXISTS (SELECT 1 FROM user_session s
                              WHERE s.family_id = :family AND s.user_id = a.id
                                AND s.rotated_at IS NULL AND s.revoked_at IS NULL)
                """).param("user", userId).param("family", familyId).query(String.class).optional();
    }
}
