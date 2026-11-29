package com.gezgin.gamification;

import com.gezgin.checkin.PointReason;
import com.gezgin.common.admin.AdminChange;
import com.gezgin.common.error.ValidationFailedException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admin face of the point rules (BR-4.1, ADM-4). {@link PointRules} reads the table on every use, so a new amount is
 * effective for the next award and nothing is cached. It is never retroactive: awards already in the ledger keep the amount they
 * were made with (BR-4.2). The caller (the admin module) checks the role and writes the audit row.
 */
@Service
public class PointRuleAdmin {

    /** The largest amount the admin API accepts. */
    public static final int MAX_AMOUNT = 100_000;

    /** One rule as the admin API shows it. */
    public record RuleRow(PointReason code, int amount) {}

    private final JdbcClient jdbc;
    private final PointRules rules;

    PointRuleAdmin(JdbcClient jdbc, PointRules rules) {
        this.jdbc = jdbc;
        this.rules = rules;
    }

    /** Every rule that has a fixed amount, in the order of {@link PointReason}. */
    @Transactional(readOnly = true)
    public List<RuleRow> list() {
        return rules.all().entrySet().stream().map(e -> new RuleRow(e.getKey(), e.getValue())).toList();
    }

    /**
     * Sets the amount of a rule.
     *
     * @throws ValidationFailedException {@code code/NotAllowed} for a reason without a fixed amount, {@code amount/Range}
     *     outside {@code 0..MAX_AMOUNT}
     */
    @Transactional
    public AdminChange<RuleRow> update(PointReason code, Integer amount) {
        if (code == null || code == PointReason.CHALLENGE_COMPLETED || code == PointReason.REVERSAL) {
            throw new ValidationFailedException("code", "NotAllowed");
        }
        if (amount == null || amount < 0 || amount > MAX_AMOUNT) {
            throw new ValidationFailedException("amount", "Range");
        }
        int before = jdbc.sql("SELECT amount FROM point_rule WHERE code = :code FOR UPDATE").param("code", code.name())
                .query(Integer.class).optional()
                .orElseThrow(() -> new ValidationFailedException("code", "NotAllowed"));
        jdbc.sql("UPDATE point_rule SET amount = :amount WHERE code = :code").param("amount", amount)
                .param("code", code.name()).update();
        Map<String, Object> was = new LinkedHashMap<>();
        was.put("amount", before);
        Map<String, Object> now = new LinkedHashMap<>();
        now.put("amount", amount);
        return AdminChange.update(null, code.name(), was, now, new RuleRow(code, amount));
    }
}
