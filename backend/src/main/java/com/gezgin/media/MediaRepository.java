package com.gezgin.media;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** SQL access to {@code media_object}. Every statement is parameterized. */
@Repository
class MediaRepository {

    /** One row of {@code media_object}. */
    record MediaRow(
            UUID id,
            UUID ownerId,
            String storageKey,
            String thumbKey,
            int width,
            int height,
            AttachmentType attachedToType,
            UUID attachedToId,
            Instant createdAt) {

        boolean attached() {
            return attachedToType != null;
        }
    }

    /** The two stored file keys of a deleted row. */
    record Keys(String storageKey, String thumbKey) {}

    private static final String COLUMNS = """
            id, owner_id, storage_key, thumb_key, width, height, attached_to_type, attached_to_id, created_at""";

    private static final RowMapper<MediaRow> ROW = (rs, n) -> new MediaRow(
            rs.getObject("id", UUID.class),
            rs.getObject("owner_id", UUID.class),
            rs.getString("storage_key"),
            rs.getString("thumb_key"),
            rs.getInt("width"),
            rs.getInt("height"),
            rs.getString("attached_to_type") == null ? null : AttachmentType.valueOf(rs.getString("attached_to_type")),
            rs.getObject("attached_to_id", UUID.class),
            instant(rs, "created_at"));

    private static final RowMapper<Keys> KEYS = (rs, n) -> new Keys(rs.getString("storage_key"), rs.getString("thumb_key"));

    private final JdbcClient jdbc;

    MediaRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    void insert(UUID id, UUID ownerId, String storageKey, String thumbKey, int width, int height, int bytes,
            Instant now) {
        jdbc.sql("""
                INSERT INTO media_object (id, owner_id, storage_key, thumb_key, content_type, width, height, bytes,
                                          created_at)
                VALUES (:id, :owner, :key, :thumb, 'image/jpeg', :width, :height, :bytes, :now)
                """)
                .param("id", id).param("owner", ownerId).param("key", storageKey).param("thumb", thumbKey)
                .param("width", width).param("height", height).param("bytes", bytes)
                .param("now", OffsetDateTime.ofInstant(now, ZoneOffset.UTC)).update();
    }

    Optional<MediaRow> findByKey(String key) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM media_object WHERE storage_key = :key OR thumb_key = :key")
                .param("key", key).query(ROW).optional();
    }

    List<MediaRow> findAll(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT " + COLUMNS + " FROM media_object WHERE id IN (:ids)")
                .param("ids", ids).query(ROW).list();
    }

    /**
     * Marks the object attached when it belongs to the owner and is still unattached. One atomic statement:
     * a concurrent cleanup or a second attach cannot both succeed.
     *
     * @return true when the object was attached by this call
     */
    boolean attach(UUID mediaId, UUID ownerId, AttachmentType type, UUID targetId) {
        return jdbc.sql("""
                UPDATE media_object SET attached_to_type = :type, attached_to_id = :target
                WHERE id = :id AND owner_id = :owner AND attached_to_type IS NULL
                """)
                .param("id", mediaId).param("owner", ownerId).param("type", type.name()).param("target", targetId)
                .update() == 1;
    }

    Optional<Keys> delete(UUID mediaId) {
        return jdbc.sql("DELETE FROM media_object WHERE id = :id RETURNING storage_key, thumb_key")
                .param("id", mediaId).query(KEYS).optional();
    }

    /** Deletes up to {@code limit} unattached rows created before {@code cutoff}; returns their file keys. */
    List<Keys> deleteUnattachedBefore(Instant cutoff, int limit) {
        return jdbc.sql("""
                DELETE FROM media_object
                WHERE id IN (SELECT id FROM media_object
                             WHERE attached_to_type IS NULL AND created_at < :cutoff
                             ORDER BY created_at LIMIT :limit
                             FOR UPDATE SKIP LOCKED)
                  AND attached_to_type IS NULL
                RETURNING storage_key, thumb_key
                """)
                .param("cutoff", OffsetDateTime.ofInstant(cutoff, ZoneOffset.UTC)).param("limit", limit)
                .query(KEYS).list();
    }

    /** Deletes every object of the owner and returns the keys of their files. */
    List<Keys> deleteAllOwnedBy(UUID ownerId) {
        return jdbc.sql("DELETE FROM media_object WHERE owner_id = :owner RETURNING storage_key, thumb_key")
                .param("owner", ownerId).query(KEYS).list();
    }
}
