-- P5-03: the badge engine (BR-7, BR-8, BR-4.5, BR-6.5, SEED_CATALOG section 3).

-- Badge definitions are data (BR-7.1): adding a badge with an existing rule type needs no deploy (ADM-9). The numbers a
-- rule needs live in `rule_params` (see DATA_MODEL section 10 for the keys of each rule type); no threshold is in code.
-- `reward_points` NULL means "the default of the tier" (point_rule BADGE_STANDARD or BADGE_SPECIAL, BR-4.5), so editing
-- the rule changes every badge that follows it; a number overrides it (0 for monthly winner badges). `sort_order` is the
-- catalog order of SEED_CATALOG section 3. The Turkish and English texts are columns; `month_name_*` is the pattern of a
-- monthly winner badge once it is earned for a month ('{month}' is replaced by 'Kasim 2026'), `name_*` is its generic name.
CREATE TABLE badge (
    id             UUID         PRIMARY KEY,
    code           VARCHAR(40)  NOT NULL,
    badge_group    VARCHAR(16)  NOT NULL,
    tier           VARCHAR(16)  NOT NULL,
    rule_type      VARCHAR(32)  NOT NULL,
    rule_params    JSONB        NOT NULL DEFAULT '{}'::jsonb,
    reward_points  INTEGER,
    artwork_key    VARCHAR(60)  NOT NULL,
    in_collection  BOOLEAN      NOT NULL,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    sort_order     INTEGER      NOT NULL,
    name_tr        VARCHAR(120) NOT NULL,
    name_en        VARCHAR(120) NOT NULL,
    month_name_tr  VARCHAR(120),
    month_name_en  VARCHAR(120),
    description_tr VARCHAR(400) NOT NULL,
    description_en VARCHAR(400) NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_badge_code UNIQUE (code),
    CONSTRAINT uq_badge_sort_order UNIQUE (sort_order),
    CONSTRAINT ck_badge_group CHECK (badge_group IN ('LANDMARK', 'CITY', 'ACHIEVEMENT', 'MONTHLY')),
    CONSTRAINT ck_badge_tier CHECK (tier IN ('STANDARD', 'SPECIAL')),
    CONSTRAINT ck_badge_rule_type CHECK (rule_type IN ('LANDMARK_ZONE', 'CITY_VISIT', 'FIRST_CHECKIN', 'DISTINCT_PLACES',
        'DISTINCT_CITIES', 'DISTINCT_COUNTRIES', 'ALL_TR_PROVINCES', 'NIGHT_CHECKINS', 'PHOTO_CHECKINS',
        'CATEGORY_DISTINCT_PLACES', 'MONTHLY_RANK')),
    CONSTRAINT ck_badge_reward CHECK (reward_points IS NULL OR reward_points >= 0),
    CONSTRAINT ck_badge_artwork_key CHECK (artwork_key ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    -- BR-7.2: monthly winner badges are outside the collection; a monthly badge has a monthly rule and the other way round.
    CONSTRAINT ck_badge_monthly CHECK ((badge_group = 'MONTHLY') = (rule_type = 'MONTHLY_RANK')),
    CONSTRAINT ck_badge_monthly_not_collected CHECK (badge_group <> 'MONTHLY' OR NOT in_collection),
    CONSTRAINT ck_badge_month_names CHECK ((month_name_tr IS NULL) = (month_name_en IS NULL)
                                           AND (badge_group = 'MONTHLY' OR month_name_tr IS NULL))
);

-- What a user earned (BR-7.5, BR-22.2). `month` is set only for monthly winner badges (one per month); the unique key treats
-- NULL as one value, so an ordinary badge is earned once. `source_checkin_id` is the check-in whose creation earned it (null for
-- a challenge reward or a monthly badge); the badge stays when the check-in is gone (BR-6.5), so the reference is cleared.
CREATE TABLE earned_badge (
    id                UUID        PRIMARY KEY,
    user_id           UUID        NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    badge_id          UUID        NOT NULL REFERENCES badge (id),
    month             CHAR(7)     CHECK (month ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    earned_at         TIMESTAMPTZ NOT NULL,
    source_checkin_id UUID        REFERENCES checkin (id) ON DELETE SET NULL,
    CONSTRAINT uq_earned_badge UNIQUE NULLS NOT DISTINCT (user_id, badge_id, month)
);
CREATE INDEX ix_earned_badge_badge ON earned_badge (badge_id);
CREATE INDEX ix_earned_badge_user_month ON earned_badge (user_id, month DESC) WHERE month IS NOT NULL;
CREATE INDEX ix_earned_badge_checkin ON earned_badge (source_checkin_id) WHERE source_checkin_id IS NOT NULL;

-- V11 left the badge reference of a notification without a foreign key until the table existed.
ALTER TABLE notification ADD CONSTRAINT fk_notification_badge FOREIGN KEY (badge_id) REFERENCES badge (id) ON DELETE CASCADE;

-- BR-4.8: "has a photo" and the photo bonus are decided when the check-in is created and editing never changes them, so
-- the number of photos at creation is stored; PHOTO_CHECKINS (BR-7.3) counts check-ins with photo_count >= 1.
ALTER TABLE checkin ADD COLUMN photo_count INTEGER NOT NULL DEFAULT 0 CHECK (photo_count >= 0);
UPDATE checkin c SET photo_count = (SELECT count(*) FROM checkin_photo p WHERE p.checkin_id = c.id);

-- ---------------------------------------------------------------------------------------------------------------
-- Seed: the 50 badges of the collection (SEED_CATALOG sections 3.1 to 3.3) and the monthly winner badges (3.4).
-- Ids are derived from the code so the seed is deterministic and idempotent (ON CONFLICT DO NOTHING).
-- ---------------------------------------------------------------------------------------------------------------

-- 3.1 Landmark badges (1 to 25): the zone is the position and the check-in radius of the seeded landmark place (V7, D-057).
INSERT INTO badge (id, code, badge_group, tier, rule_type, rule_params, reward_points, artwork_key, in_collection, active,
                   sort_order, name_tr, name_en, description_tr, description_en)
SELECT md5('gezgin-badge:' || v.code)::uuid, v.code, 'LANDMARK', 'STANDARD', 'LANDMARK_ZONE',
       jsonb_build_object('lat', p.latitude, 'lng', p.longitude, 'radiusMeters', p.checkin_radius_m),
       NULL, lower(replace(v.code, '_', '-')), TRUE, TRUE, v.sort_order, v.name_tr, v.name_en,
       v.name_tr || ' yakınında check-in yaparak bu özel durağı koleksiyonuna ekle.',
       'Check in near ' || v.name_en || ' to add this landmark to your collection.'
FROM (VALUES
    (1, 'LM_TOPKAPI', 'Topkapı Sarayı', 'Topkapı Palace'),
    (2, 'LM_AYASOFYA', 'Ayasofya', 'Hagia Sophia'),
    (3, 'LM_GALATA', 'Galata Kulesi', 'Galata Tower'),
    (4, 'LM_SULTANAHMET', 'Sultanahmet Camii', 'Blue Mosque'),
    (5, 'LM_KIZ_KULESI', 'Kız Kulesi', 'Maiden''s Tower'),
    (6, 'LM_DOLMABAHCE', 'Dolmabahçe Sarayı', 'Dolmabahçe Palace'),
    (7, 'LM_ANITKABIR', 'Anıtkabir', 'Anıtkabir'),
    (8, 'LM_EFES', 'Efes Antik Kenti', 'Ephesus'),
    (9, 'LM_GOBEKLITEPE', 'Göbeklitepe', 'Göbeklitepe'),
    (10, 'LM_KAPADOKYA', 'Kapadokya', 'Cappadocia'),
    (11, 'LM_PAMUKKALE', 'Pamukkale', 'Pamukkale'),
    (12, 'LM_SUMELA', 'Sümela Manastırı', 'Sümela Monastery'),
    (13, 'LM_NEMRUT', 'Nemrut Dağı', 'Mount Nemrut'),
    (14, 'LM_TROYA', 'Troya Antik Kenti', 'Troy'),
    (15, 'LM_ASPENDOS', 'Aspendos', 'Aspendos'),
    (16, 'LM_BERGAMA', 'Bergama Akropolü', 'Pergamon Acropolis'),
    (17, 'LM_ANI', 'Ani Harabeleri', 'Ruins of Ani'),
    (18, 'LM_ISHAK_PASA', 'İshak Paşa Sarayı', 'İshak Paşa Palace'),
    (19, 'LM_MEVLANA', 'Mevlana Müzesi', 'Mevlana Museum'),
    (20, 'LM_SELIMIYE', 'Selimiye Camii', 'Selimiye Mosque'),
    (21, 'LM_SAFRANBOLU', 'Safranbolu Çarşısı', 'Safranbolu Old Town'),
    (22, 'LM_ZEUGMA', 'Zeugma Mozaik Müzesi', 'Zeugma Mosaic Museum'),
    (23, 'LM_OLUDENIZ', 'Ölüdeniz', 'Ölüdeniz'),
    (24, 'LM_UZUNGOL', 'Uzungöl', 'Uzungöl'),
    (25, 'LM_BODRUM_KALESI', 'Bodrum Kalesi', 'Bodrum Castle')
) AS v (sort_order, code, name_tr, name_en)
JOIN place p ON p.provider = 'SEED' AND p.external_id = v.code
ON CONFLICT DO NOTHING;

-- 3.2 City badges (26 to 37): the first valid check-in in the city (province plate code).
INSERT INTO badge (id, code, badge_group, tier, rule_type, rule_params, reward_points, artwork_key, in_collection, active,
                   sort_order, name_tr, name_en, description_tr, description_en)
SELECT md5('gezgin-badge:' || v.code)::uuid, v.code, 'CITY', 'STANDARD', 'CITY_VISIT',
       jsonb_build_object('countryCode', 'TR', 'provinceCode', v.province_code),
       NULL, lower(replace(v.code, '_', '-')), TRUE, TRUE, v.sort_order, v.name_tr, v.name_en,
       v.name_tr || ' şehrinde ilk check-in''ini yap ve şehrin rozetini kazan.',
       'Make your first check-in in ' || v.name_en || ' to earn the city badge.'
FROM (VALUES
    (26, 'CITY_ISTANBUL', 'İstanbul', 'İstanbul', '34'),
    (27, 'CITY_ANKARA', 'Ankara', 'Ankara', '06'),
    (28, 'CITY_IZMIR', 'İzmir', 'İzmir', '35'),
    (29, 'CITY_ANTALYA', 'Antalya', 'Antalya', '07'),
    (30, 'CITY_BURSA', 'Bursa', 'Bursa', '16'),
    (31, 'CITY_KONYA', 'Konya', 'Konya', '42'),
    (32, 'CITY_TRABZON', 'Trabzon', 'Trabzon', '61'),
    (33, 'CITY_GAZIANTEP', 'Gaziantep', 'Gaziantep', '27'),
    (34, 'CITY_EDIRNE', 'Edirne', 'Edirne', '22'),
    (35, 'CITY_MARDIN', 'Mardin', 'Mardin', '47'),
    (36, 'CITY_CANAKKALE', 'Çanakkale', 'Çanakkale', '17'),
    (37, 'CITY_MUGLA', 'Muğla', 'Muğla', '48')
) AS v (sort_order, code, name_tr, name_en, province_code)
ON CONFLICT DO NOTHING;

-- 3.3 Achievement badges (38 to 50).
INSERT INTO badge (id, code, badge_group, tier, rule_type, rule_params, reward_points, artwork_key, in_collection, active,
                   sort_order, name_tr, name_en, description_tr, description_en)
SELECT md5('gezgin-badge:' || v.code)::uuid, v.code, 'ACHIEVEMENT', v.tier, v.rule_type, v.rule_params::jsonb,
       NULL, lower(replace(v.code, '_', '-')), TRUE, TRUE, v.sort_order, v.name_tr, v.name_en, v.description_tr,
       v.description_en
FROM (VALUES
    (38, 'ACH_FIRST_STEP', 'İlk Adım', 'First Step', 'STANDARD', 'FIRST_CHECKIN', '{}',
        'İlk puan getiren check-in''ini yap ve gezginlik yolculuğuna başla.',
        'Make your first scoring check-in and start your journey as a traveler.'),
    (39, 'ACH_NEW_TRAVELER', 'Yeni Gezgin', 'New Traveler', 'STANDARD', 'DISTINCT_PLACES', '{"n": 10}',
        '10 farklı yerde check-in yaparak yeni bir gezgin ol.',
        'Check in at 10 different places to become a new traveler.'),
    (40, 'ACH_EXPERIENCED_TRAVELER', 'Deneyimli Gezgin', 'Experienced Traveler', 'SPECIAL', 'DISTINCT_PLACES', '{"n": 50}',
        '50 farklı yerde check-in yaparak deneyimli bir gezgin ol.',
        'Check in at 50 different places to become an experienced traveler.'),
    (41, 'ACH_MASTER_TRAVELER', 'Usta Gezgin', 'Master Traveler', 'SPECIAL', 'DISTINCT_PLACES', '{"n": 100}',
        '100 farklı yerde check-in yaparak usta gezgin ol.',
        'Check in at 100 different places to become a master traveler.'),
    (42, 'ACH_CITY_EXPLORER', 'Şehir Kaşifi', 'City Explorer', 'STANDARD', 'DISTINCT_CITIES', '{"n": 5}',
        '5 farklı şehirde check-in yaparak şehirleri keşfet.',
        'Check in in 5 different cities to explore the map.'),
    (43, 'ACH_ANATOLIA_EXPLORER', 'Anadolu Kaşifi', 'Anatolia Explorer', 'SPECIAL', 'DISTINCT_CITIES', '{"n": 20}',
        '20 farklı şehirde check-in yaparak Anadolu''yu keşfet.',
        'Check in in 20 different cities to explore Anatolia.'),
    (44, 'ACH_TURKEY_EXPLORER', 'Türkiye Kaşifi', 'Turkey Explorer', 'SPECIAL', 'ALL_TR_PROVINCES', '{}',
        'Türkiye''nin 81 ilinin hepsinde check-in yaparak ülkeyi baştan sona keşfet.',
        'Check in in all 81 provinces of Turkey to explore the whole country.'),
    (45, 'ACH_WORLD_TRAVELER', 'Dünya Gezgini', 'World Traveler', 'SPECIAL', 'DISTINCT_COUNTRIES', '{"n": 5}',
        '5 farklı ülkede check-in yaparak dünya gezgini ol.',
        'Check in in 5 different countries to become a world traveler.'),
    (46, 'ACH_NIGHT_TRAVELER', 'Gece Gezgini', 'Night Traveler', 'STANDARD', 'NIGHT_CHECKINS',
        '{"n": 10, "fromHour": 21, "toHour": 6}',
        'Akşam 21:00 ile sabah 06:00 arasında 10 check-in yaparak gece gezgini ol.',
        'Make 10 check-ins between 21:00 and 06:00 to become a night traveler.'),
    (47, 'ACH_PHOTOGRAPHER', 'Fotoğrafçı', 'Photographer', 'STANDARD', 'PHOTO_CHECKINS', '{"n": 25}',
        '25 fotoğraflı check-in yaparak anılarını ölümsüzleştir.',
        'Make 25 check-ins with a photo to capture your memories.'),
    (48, 'ACH_MUSEUM_LOVER', 'Müze Kurdu', 'Museum Lover', 'STANDARD', 'CATEGORY_DISTINCT_PLACES',
        '{"categories": ["MUSEUM"], "n": 10}',
        '10 farklı müzede check-in yaparak müze kurdu ol.',
        'Check in at 10 different museums to become a museum lover.'),
    (49, 'ACH_NATURE_LOVER', 'Doğa Tutkunu', 'Nature Lover', 'STANDARD', 'CATEGORY_DISTINCT_PLACES',
        '{"categories": ["NATURAL_SITE", "PARK"], "n": 10}',
        '10 farklı doğal güzellikte veya parkta check-in yaparak doğa tutkunu ol.',
        'Check in at 10 different natural sites or parks to become a nature lover.'),
    (50, 'ACH_HISTORY_BUFF', 'Tarih Meraklısı', 'History Buff', 'STANDARD', 'CATEGORY_DISTINCT_PLACES',
        '{"categories": ["HISTORIC_SITE", "ANCIENT_CITY", "MONUMENT"], "n": 10}',
        '10 farklı tarihi yapıda, antik kentte veya anıtta check-in yaparak tarih meraklısı ol.',
        'Check in at 10 different historic sites, ancient cities or monuments to become a history buff.')
) AS v (sort_order, code, name_tr, name_en, tier, rule_type, rule_params, description_tr, description_en)
ON CONFLICT DO NOTHING;

-- 3.4 Monthly winner badges, outside the collection (BR-7.2), granted by the monthly close (P5-05). They award 0 points
-- (BR-4.5) and are earned once per month.
INSERT INTO badge (id, code, badge_group, tier, rule_type, rule_params, reward_points, artwork_key, in_collection, active,
                   sort_order, name_tr, name_en, month_name_tr, month_name_en, description_tr, description_en)
SELECT md5('gezgin-badge:' || v.code)::uuid, v.code, 'MONTHLY', 'STANDARD', 'MONTHLY_RANK',
       jsonb_build_object('rank', v.rank_n), 0, lower(replace(v.code, '_', '-')), FALSE, TRUE, v.sort_order,
       v.name_tr, v.name_en, v.month_name_tr, v.month_name_en, v.description_tr, v.description_en
FROM (VALUES
    (51, 'MONTHLY_CHAMPION', 1, 'Aylık Şampiyon', 'Monthly Champion', '{month} Şampiyonu', '{month} Champion',
        'Bir ayı liderlik tablosunun zirvesinde bitirenlere verilir.',
        'Awarded to whoever finishes a month at the top of the leaderboard.'),
    (52, 'MONTHLY_SECOND', 2, 'Aylık İkinci', 'Monthly Runner-up', '{month} İkincisi', '{month} Runner-up',
        'Bir ayı liderlik tablosunda ikinci bitirenlere verilir.',
        'Awarded to whoever finishes a month in second place on the leaderboard.'),
    (53, 'MONTHLY_THIRD', 3, 'Aylık Üçüncü', 'Monthly Third Place', '{month} Üçüncüsü', '{month} Third Place',
        'Bir ayı liderlik tablosunda üçüncü bitirenlere verilir.',
        'Awarded to whoever finishes a month in third place on the leaderboard.')
) AS v (sort_order, code, rank_n, name_tr, name_en, month_name_tr, month_name_en, description_tr, description_en)
ON CONFLICT DO NOTHING;
