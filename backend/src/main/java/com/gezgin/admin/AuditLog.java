package com.gezgin.admin;

import com.gezgin.common.admin.AdminChange;
import com.gezgin.common.graphql.TimeIdCursor;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * The audit log of admin writes (BR-20.4). {@link #record} runs inside the transaction of the write (it requires one), so a write
 * and its row commit or fail together. The log is append-only: this class has an insert and a read, and the database refuses
 * every other change (trigger {@code trg_admin_audit_log_guard}, V17). The documents hold the changed fields and ids only
 * (see {@link AdminChange}), never a name or an email of a person.
 */
@Service
public class AuditLog {

    /** One row of the log. */
    public record Entry(UUID id, UUID adminId, String adminUsername, String action, String entityType, UUID entityId,
            String entityKey, String before, String after, Instant createdAt) {}

    /** A page of the log. */
    public record EntryPage(List<Entry> rows, boolean hasNext) {}

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final JdbcClient jdbc;
    private final Clock clock;

    AuditLog(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    /** Appends the row of one admin write; must be called in the transaction of the write. */
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID record(UUID adminId, String action, String entityType, AdminChange<?> change) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO admin_audit_log (id, admin_id, action, entity_type, entity_id, entity_key, before_json,
                                             after_json, created_at)
                VALUES (:id, :admin, :action, :type, :entityId, :entityKey, CAST(:before AS jsonb), CAST(:after AS jsonb), :at)""")
                .param("id", id).param("admin", adminId).param("action", action).param("type", entityType)
                .param("entityId", change.entityId()).param("entityKey", change.entityKey())
                .param("before", change.before() == null ? null : JSON.writeValueAsString(change.before()))
                .param("after", change.after() == null ? null : JSON.writeValueAsString(change.after()))
                .param("at", utc(clock.instant().truncatedTo(ChronoUnit.MICROS))).update();
        return id;
    }

    /** The log, newest first; every filter is optional (through {@code ix_admin_audit_created} and its siblings). */
    @Transactional(readOnly = true)
    public EntryPage list(String entityType, String action, UUID adminId, TimeIdCursor after, int limit) {
        StringBuilder sql = new StringBuilder("""
                SELECT l.id, l.admin_id, a.username AS admin_username, l.action, l.entity_type, l.entity_id, l.entity_key,
                       l.before_json::text AS before_json, l.after_json::text AS after_json, l.created_at
                  FROM admin_audit_log l LEFT JOIN user_account a ON a.id = l.admin_id WHERE TRUE""");
        if (entityType != null) {
            sql.append(" AND l.entity_type = :type");
        }
        if (action != null) {
            sql.append(" AND l.action = :action");
        }
        if (adminId != null) {
            sql.append(" AND l.admin_id = :admin");
        }
        if (after != null) {
            sql.append(" AND (l.created_at, l.id) < (:afterTime, :afterId)");
        }
        sql.append(" ORDER BY l.created_at DESC, l.id DESC LIMIT :limit");
        StatementSpec spec = jdbc.sql(sql.toString()).param("limit", limit + 1);
        if (entityType != null) {
            spec = spec.param("type", entityType);
        }
        if (action != null) {
            spec = spec.param("action", action);
        }
        if (adminId != null) {
            spec = spec.param("admin", adminId);
        }
        if (after != null) {
            spec = spec.param("afterTime", utc(after.time())).param("afterId", after.id());
        }
        List<Entry> rows = new ArrayList<>(spec.query((rs, n) -> new Entry(rs.getObject("id", UUID.class),
                rs.getObject("admin_id", UUID.class), rs.getString("admin_username"), rs.getString("action"),
                rs.getString("entity_type"), rs.getObject("entity_id", UUID.class), rs.getString("entity_key"),
                rs.getString("before_json"), rs.getString("after_json"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant())).list());
        boolean hasNext = rows.size() > limit;
        return new EntryPage(hasNext ? rows.subList(0, limit) : rows, hasNext);
    }
}
