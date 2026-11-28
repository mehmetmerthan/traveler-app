-- Runtime configuration overrides (DATA_MODEL section 7, BR-2).
-- A row overrides the default declared in code for its key; no row means "use the default".
CREATE TABLE app_config (
    key        VARCHAR(100) PRIMARY KEY,
    value      TEXT         NOT NULL,
    updated_by UUID,
    updated_at TIMESTAMPTZ  NOT NULL
);
