-- Uploaded images (DATA_MODEL section 3, BR-17). A row is "unattached" until a profile or check-in uses it;
-- unattached rows older than 24 hours are removed by the cleanup job together with their files (BR-17.3).

CREATE TABLE media_object (
    id               UUID PRIMARY KEY,
    owner_id         UUID         NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    -- Unguessable random keys of the stored files (at least 128 bits), different for the two versions.
    storage_key      VARCHAR(64)  NOT NULL,
    thumb_key        VARCHAR(64)  NOT NULL,
    content_type     VARCHAR(32)  NOT NULL DEFAULT 'image/jpeg',
    -- Dimensions and size of the display version.
    width            INTEGER      NOT NULL CHECK (width > 0),
    height           INTEGER      NOT NULL CHECK (height > 0),
    bytes            INTEGER      NOT NULL CHECK (bytes > 0),
    attached_to_type VARCHAR(16)  CHECK (attached_to_type IN ('AVATAR', 'COVER', 'CHECKIN')),
    attached_to_id   UUID,
    created_at       TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_media_object_storage_key UNIQUE (storage_key),
    CONSTRAINT uq_media_object_thumb_key UNIQUE (thumb_key),
    CONSTRAINT ck_media_object_attachment CHECK ((attached_to_type IS NULL) = (attached_to_id IS NULL))
);

CREATE INDEX ix_media_object_owner ON media_object (owner_id);
-- The cleanup job scans only unattached rows by age.
CREATE INDEX ix_media_object_unattached ON media_object (created_at) WHERE attached_to_type IS NULL;
