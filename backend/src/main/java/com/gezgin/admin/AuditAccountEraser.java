package com.gezgin.admin;

import com.gezgin.identity.AccountDataEraser;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Account deletion (BR-16.11, DATA_MODEL section 9): audit rows are kept with the user reference cleared. {@code admin_id} is
 * cleared by the foreign key ({@code ON DELETE SET NULL}) when the administrator's account goes; this eraser clears
 * {@code entity_id} of the rows about the deleted user (suspension and its lifting), so the log keeps what was done and no longer
 * says to whom. The append-only trigger allows exactly these two changes. It takes no lock of the lock order.
 */
@Component
@Order(45)
class AuditAccountEraser implements AccountDataEraser {

    private final JdbcClient jdbc;

    AuditAccountEraser(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void erase(UUID userId) {
        jdbc.sql("UPDATE admin_audit_log SET entity_id = NULL WHERE entity_type = 'USER' AND entity_id = :id")
                .param("id", userId).update();
    }
}
