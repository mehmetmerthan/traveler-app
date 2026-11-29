-- Places (DATA_MODEL section 2, BR-18): categories with their check-in radius, places with region fields and the
-- per-user visit summary that place detail reads (P3-03 writes it).

-- The 16 categories of SEED_CATALOG section 1, in that order (sort_order). checkin_radius_m is the per-category value of
-- BR-2: 1000 for the wide-area class (checkin.wideAreaRadiusMeters), 200 for the default class
-- (checkin.defaultRadiusMeters); a test keeps the seeds equal to those two settings. The effective radius is
-- place override, else this value, else checkin.defaultRadiusMeters.
CREATE TABLE place_category (
    code             VARCHAR(32)  PRIMARY KEY,
    name_tr          VARCHAR(80)  NOT NULL,
    name_en          VARCHAR(80)  NOT NULL,
    checkin_radius_m INTEGER      CHECK (checkin_radius_m IS NULL OR checkin_radius_m > 0),
    sort_order       INTEGER      NOT NULL UNIQUE
);

INSERT INTO place_category (code, name_tr, name_en, checkin_radius_m, sort_order) VALUES
    ('HISTORIC_SITE', 'Tarihi Yapı', 'Historic Site', 200, 1),
    ('MUSEUM', 'Müze', 'Museum', 200, 2),
    ('ANCIENT_CITY', 'Antik Kent', 'Ancient City', 1000, 3),
    ('MONUMENT', 'Anıt', 'Monument', 200, 4),
    ('PLACE_OF_WORSHIP', 'Cami ve İbadethane', 'Place of Worship', 200, 5),
    ('NATURAL_SITE', 'Doğal Güzellik', 'Natural Site', 1000, 6),
    ('PARK', 'Park', 'Park', 1000, 7),
    ('RESTAURANT', 'Restoran', 'Restaurant', 200, 8),
    ('CAFE', 'Kafe', 'Cafe', 200, 9),
    ('SHOPPING_MALL', 'Alışveriş Merkezi', 'Shopping Mall', 1000, 10),
    ('UNIVERSITY', 'Üniversite', 'University', 1000, 11),
    ('HOTEL', 'Otel', 'Hotel', 200, 12),
    ('AIRPORT', 'Havalimanı', 'Airport', 1000, 13),
    ('TRAIN_STATION', 'Tren İstasyonu', 'Train Station', 200, 14),
    ('TOURIST_AREA', 'Turistik Bölge', 'Tourist Area', 1000, 15),
    ('OTHER', 'Diğer', 'Other', 200, 16);

-- A place is a seeded landmark (provider SEED, external id = landmark code) or a provider place (GOOGLE, the
-- provider's place id). name_normalized and search_text hold the TextFolding form (case, accent and Turkish-letter
-- insensitive matching); search_text also holds the address, locality, admin area and, for landmarks, the English name.
-- photo_url and photo_attribution replace the baseline's photo_ref: the contract exposes an absolute URL and the
-- attribution text the provider requires (BR-18.3).
CREATE TABLE place (
    id                UUID             PRIMARY KEY,
    provider          VARCHAR(16)      NOT NULL CHECK (provider IN ('SEED', 'GOOGLE')),
    external_id       VARCHAR(255),
    name              VARCHAR(255)     NOT NULL,
    name_normalized   VARCHAR(255)     NOT NULL,
    search_text       VARCHAR(1200)    NOT NULL,
    category_code     VARCHAR(32)      NOT NULL REFERENCES place_category (code),
    latitude          DOUBLE PRECISION NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude         DOUBLE PRECISION NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    address           VARCHAR(500),
    locality          VARCHAR(120),
    admin_area        VARCHAR(120),
    province_code     CHAR(2)          REFERENCES province (code),
    country_code      CHAR(2)          NOT NULL CHECK (country_code = upper(country_code)),
    photo_url         VARCHAR(500),
    photo_attribution VARCHAR(500),
    checkin_radius_m  INTEGER          CHECK (checkin_radius_m IS NULL OR checkin_radius_m > 0),
    last_synced_at    TIMESTAMPTZ,
    checkin_count_30d INTEGER          NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ      NOT NULL
);

-- BR-18.1: the same provider place is never stored twice. Seeded and provider places each carry an external id.
CREATE UNIQUE INDEX uq_place_provider_external ON place (provider, external_id) WHERE external_id IS NOT NULL;
-- ARCHITECTURE section 3.4: B-tree on the coordinates serves the bounding-box prefilter of the nearby search.
CREATE INDEX ix_place_lat_lng ON place (latitude, longitude);
CREATE INDEX ix_place_province ON place (province_code) WHERE province_code IS NOT NULL;
CREATE INDEX ix_place_country_admin ON place (country_code, admin_area);

-- One row per (user, place): the check-in pipeline of P3-03 maintains it (BR-1.6); place detail reads it. The row
-- holds only dates and a counter of the user's own activity, so it goes with the account by cascade (D-049): no
-- eraser is needed. A place cannot be deleted while visits point to it.
CREATE TABLE user_place_visit (
    user_id        UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    place_id       UUID        NOT NULL REFERENCES place (id),
    visit_count    INTEGER     NOT NULL CHECK (visit_count >= 0),
    first_visit_at TIMESTAMPTZ NOT NULL,
    last_visit_at  TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (user_id, place_id)
);

CREATE INDEX ix_user_place_visit_place ON user_place_visit (place_id);
