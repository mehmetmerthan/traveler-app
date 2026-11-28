package com.gezgin.social;

import com.gezgin.social.VisibilityPolicy.TargetFacts;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads the two facts about a target that the policy needs: suspended and private. */
@Repository
class VisibilityFacts {

    private final JdbcClient jdbc;

    VisibilityFacts(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<TargetFacts> find(UUID targetId) {
        return jdbc.sql("""
                SELECT a.suspended_at IS NOT NULL AS suspended, a.email_verified_at IS NULL AS unverified, p.is_private
                FROM user_account a JOIN user_profile p ON p.user_id = a.id
                WHERE a.id = :id
                """).param("id", targetId)
                .query((rs, n) -> new TargetFacts(rs.getBoolean("suspended"), rs.getBoolean("unverified"), rs.getBoolean("is_private")))
                .optional();
    }
}
