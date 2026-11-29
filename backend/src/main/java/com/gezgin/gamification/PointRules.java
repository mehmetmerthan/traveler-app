package com.gezgin.gamification;

import com.gezgin.checkin.PointReason;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Typed access to the {@code point_rule} table (BR-4.1, SEED_CATALOG section 2). Amounts are read from the table on every
 * call, so an administrator's change (P6-01) takes effect at once; nothing in code holds a number.
 */
@Component
public class PointRules {

    private final JdbcClient jdbc;

    PointRules(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Every rule that has a fixed amount. */
    public Map<PointReason, Integer> all() {
        Map<PointReason, Integer> rules = new EnumMap<>(PointReason.class);
        jdbc.sql("SELECT code, amount FROM point_rule").query((rs, n) -> {
            rules.put(PointReason.valueOf(rs.getString("code")), rs.getInt("amount"));
            return null;
        }).list();
        return rules;
    }

    /**
     * The amount of a rule. {@code CHALLENGE_COMPLETED} and {@code REVERSAL} have no fixed amount, and a missing row is a
     * configuration error: both are {@link IllegalStateException}.
     */
    public int amount(PointReason reason) {
        return jdbc.sql("SELECT amount FROM point_rule WHERE code = :code").param("code", reason.name())
                .query(Integer.class).optional()
                .orElseThrow(() -> new IllegalStateException("No point rule " + reason));
    }
}
