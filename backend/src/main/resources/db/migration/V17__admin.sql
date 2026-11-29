-- P6-01: the admin API (BR-20.3, BR-20.4, PRD section 30).

-- The audit log (BR-20.4): one row per admin write, written in the transaction of the write. It is append-only: the trigger below
-- refuses every DELETE and every UPDATE except the one account deletion needs, clearing the references to the account
-- (`admin_id`, and `entity_id` of a USER row), as DATA_MODEL section 9 says. `entity_id` is the id of the entity (no foreign key: it
-- may name any table); `entity_key` is the key of an entity that has no id (a configuration key, a point rule or category code).
-- The two JSON documents hold the changed fields and ids only, never names or emails, so a deleted user leaves nothing personal.
CREATE TABLE admin_audit_log (
    id          UUID         PRIMARY KEY,
    admin_id    UUID         REFERENCES user_account (id) ON DELETE SET NULL,
    action      VARCHAR(40)  NOT NULL,
    entity_type VARCHAR(30)  NOT NULL,
    entity_id   UUID,
    entity_key  VARCHAR(100),
    before_json JSONB,
    after_json  JSONB,
    created_at  TIMESTAMPTZ  NOT NULL
);
-- The log read (newest first, optionally one entity type or one administrator) and the cascade of the account reference.
CREATE INDEX ix_admin_audit_created ON admin_audit_log (created_at DESC, id DESC);
CREATE INDEX ix_admin_audit_type_created ON admin_audit_log (entity_type, created_at DESC, id DESC);
CREATE INDEX ix_admin_audit_admin ON admin_audit_log (admin_id, created_at DESC, id DESC) WHERE admin_id IS NOT NULL;
CREATE INDEX ix_admin_audit_entity ON admin_audit_log (entity_id) WHERE entity_id IS NOT NULL;

CREATE FUNCTION admin_audit_log_guard() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'UPDATE'
       AND NEW.id = OLD.id AND NEW.action = OLD.action AND NEW.entity_type = OLD.entity_type
       AND NEW.entity_key IS NOT DISTINCT FROM OLD.entity_key
       AND NEW.before_json IS NOT DISTINCT FROM OLD.before_json AND NEW.after_json IS NOT DISTINCT FROM OLD.after_json
       AND NEW.created_at = OLD.created_at
       AND (NEW.admin_id IS NULL OR NEW.admin_id IS NOT DISTINCT FROM OLD.admin_id)
       AND (NEW.entity_id IS NULL OR NEW.entity_id IS NOT DISTINCT FROM OLD.entity_id) THEN
        RETURN NEW;
    END IF;
    RAISE EXCEPTION 'admin_audit_log is append-only' USING ERRCODE = 'integrity_constraint_violation';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_admin_audit_log_guard BEFORE UPDATE OR DELETE ON admin_audit_log
    FOR EACH ROW EXECUTE FUNCTION admin_audit_log_guard();

-- Places: an administrator can hide a place (`active`) and edit it; an edited provider place keeps the edit when the provider is read
-- again (D-057): `admin_fields` names the edited columns and the refresh (PlaceStore) leaves only those alone; `admin_edited` is true when it is not empty.
ALTER TABLE place ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE place ADD COLUMN admin_edited BOOLEAN NOT NULL DEFAULT FALSE;
-- The fields an administrator edited (column names); only these are frozen when the provider is read again, the others keep following it.
ALTER TABLE place ADD COLUMN admin_fields TEXT[] NOT NULL DEFAULT '{}';

-- Categories: the icon key is data (the app falls back for an unknown key) and a category can be switched off the picker lists.
ALTER TABLE place_category ADD COLUMN icon_key VARCHAR(40);
UPDATE place_category SET icon_key = lower(replace(code, '_', '-'));
ALTER TABLE place_category ALTER COLUMN icon_key SET NOT NULL;
ALTER TABLE place_category ADD CONSTRAINT ck_place_category_icon_key CHECK (icon_key ~ '^[a-z0-9]+(-[a-z0-9]+)*$');
ALTER TABLE place_category ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;

-- A resolution note of a report (BR-20.2, ADM-6): written about the reported user, so it goes with the report when the account goes.
ALTER TABLE report ADD COLUMN resolution_note VARCHAR(500);

-- Usage statistics (ADM-8): the accounts created in a period and the sessions started or refreshed in a period.
CREATE INDEX ix_user_account_created ON user_account (created_at);
CREATE INDEX ix_user_session_created ON user_session (created_at);

-- The list of flagged check-ins (ADM-6) pages by (created_at, id): ix_checkin_flagged (V8) has only the time, so the tie-break on
-- the id would need a sort, and without a dedicated index the planner may walk every check-in backwards looking for the few that
-- are flagged. This partial index holds exactly the live flagged rows in the order of the list.
CREATE INDEX ix_checkin_flagged_page ON checkin (created_at DESC, id DESC)
    WHERE moderation_flag IS NOT NULL AND deleted_at IS NULL;
