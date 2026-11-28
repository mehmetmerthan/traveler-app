-- Profile (DATA_MODEL sections 1 and 2): the 81 provinces, the remaining user_profile columns and social links.

-- SEED_CATALOG section 4. Codes are the plate codes; artwork keys are 'hometown-<code>' (BR-8.4).
CREATE TABLE province (
    code        CHAR(2)      PRIMARY KEY CHECK (code ~ '^(0[1-9]|[1-7][0-9]|8[01])$'),
    name        VARCHAR(40)  NOT NULL,
    artwork_key VARCHAR(16)  NOT NULL,
    CONSTRAINT uq_province_name UNIQUE (name),
    CONSTRAINT uq_province_artwork_key UNIQUE (artwork_key)
);

INSERT INTO province (code, name, artwork_key) VALUES
    ('01', 'Adana', 'hometown-01'),
    ('02', 'Adıyaman', 'hometown-02'),
    ('03', 'Afyonkarahisar', 'hometown-03'),
    ('04', 'Ağrı', 'hometown-04'),
    ('05', 'Amasya', 'hometown-05'),
    ('06', 'Ankara', 'hometown-06'),
    ('07', 'Antalya', 'hometown-07'),
    ('08', 'Artvin', 'hometown-08'),
    ('09', 'Aydın', 'hometown-09'),
    ('10', 'Balıkesir', 'hometown-10'),
    ('11', 'Bilecik', 'hometown-11'),
    ('12', 'Bingöl', 'hometown-12'),
    ('13', 'Bitlis', 'hometown-13'),
    ('14', 'Bolu', 'hometown-14'),
    ('15', 'Burdur', 'hometown-15'),
    ('16', 'Bursa', 'hometown-16'),
    ('17', 'Çanakkale', 'hometown-17'),
    ('18', 'Çankırı', 'hometown-18'),
    ('19', 'Çorum', 'hometown-19'),
    ('20', 'Denizli', 'hometown-20'),
    ('21', 'Diyarbakır', 'hometown-21'),
    ('22', 'Edirne', 'hometown-22'),
    ('23', 'Elazığ', 'hometown-23'),
    ('24', 'Erzincan', 'hometown-24'),
    ('25', 'Erzurum', 'hometown-25'),
    ('26', 'Eskişehir', 'hometown-26'),
    ('27', 'Gaziantep', 'hometown-27'),
    ('28', 'Giresun', 'hometown-28'),
    ('29', 'Gümüşhane', 'hometown-29'),
    ('30', 'Hakkâri', 'hometown-30'),
    ('31', 'Hatay', 'hometown-31'),
    ('32', 'Isparta', 'hometown-32'),
    ('33', 'Mersin', 'hometown-33'),
    ('34', 'İstanbul', 'hometown-34'),
    ('35', 'İzmir', 'hometown-35'),
    ('36', 'Kars', 'hometown-36'),
    ('37', 'Kastamonu', 'hometown-37'),
    ('38', 'Kayseri', 'hometown-38'),
    ('39', 'Kırklareli', 'hometown-39'),
    ('40', 'Kırşehir', 'hometown-40'),
    ('41', 'Kocaeli', 'hometown-41'),
    ('42', 'Konya', 'hometown-42'),
    ('43', 'Kütahya', 'hometown-43'),
    ('44', 'Malatya', 'hometown-44'),
    ('45', 'Manisa', 'hometown-45'),
    ('46', 'Kahramanmaraş', 'hometown-46'),
    ('47', 'Mardin', 'hometown-47'),
    ('48', 'Muğla', 'hometown-48'),
    ('49', 'Muş', 'hometown-49'),
    ('50', 'Nevşehir', 'hometown-50'),
    ('51', 'Niğde', 'hometown-51'),
    ('52', 'Ordu', 'hometown-52'),
    ('53', 'Rize', 'hometown-53'),
    ('54', 'Sakarya', 'hometown-54'),
    ('55', 'Samsun', 'hometown-55'),
    ('56', 'Siirt', 'hometown-56'),
    ('57', 'Sinop', 'hometown-57'),
    ('58', 'Sivas', 'hometown-58'),
    ('59', 'Tekirdağ', 'hometown-59'),
    ('60', 'Tokat', 'hometown-60'),
    ('61', 'Trabzon', 'hometown-61'),
    ('62', 'Tunceli', 'hometown-62'),
    ('63', 'Şanlıurfa', 'hometown-63'),
    ('64', 'Uşak', 'hometown-64'),
    ('65', 'Van', 'hometown-65'),
    ('66', 'Yozgat', 'hometown-66'),
    ('67', 'Zonguldak', 'hometown-67'),
    ('68', 'Aksaray', 'hometown-68'),
    ('69', 'Bayburt', 'hometown-69'),
    ('70', 'Karaman', 'hometown-70'),
    ('71', 'Kırıkkale', 'hometown-71'),
    ('72', 'Batman', 'hometown-72'),
    ('73', 'Şırnak', 'hometown-73'),
    ('74', 'Bartın', 'hometown-74'),
    ('75', 'Ardahan', 'hometown-75'),
    ('76', 'Iğdır', 'hometown-76'),
    ('77', 'Yalova', 'hometown-77'),
    ('78', 'Karabük', 'hometown-78'),
    ('79', 'Kilis', 'hometown-79'),
    ('80', 'Osmaniye', 'hometown-80'),
    ('81', 'Düzce', 'hometown-81');

-- Remaining user_profile columns (identity created first_name, last_name and language in V2).
-- Deleting a province or a media object never deletes a profile: the reference is cleared.
ALTER TABLE user_profile
    ADD COLUMN bio                    VARCHAR(160),
    ADD COLUMN avatar_media_id        UUID REFERENCES media_object (id) ON DELETE SET NULL,
    ADD COLUMN cover_media_id         UUID REFERENCES media_object (id) ON DELETE SET NULL,
    ADD COLUMN is_private             BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN hometown_province_code CHAR(2) REFERENCES province (code) ON DELETE SET NULL;

CREATE INDEX ix_user_profile_hometown ON user_profile (hometown_province_code)
    WHERE hometown_province_code IS NOT NULL;

-- Links on a profile, at most one per platform (PRF-6).
CREATE TABLE social_link (
    id       UUID PRIMARY KEY,
    user_id  UUID         NOT NULL REFERENCES user_account (id) ON DELETE CASCADE,
    platform VARCHAR(16)  NOT NULL CHECK (platform IN
                 ('INSTAGRAM', 'X', 'FACEBOOK', 'TIKTOK', 'YOUTUBE', 'LINKEDIN', 'WEBSITE')),
    url      VARCHAR(200) NOT NULL,
    CONSTRAINT uq_social_link_user_platform UNIQUE (user_id, platform)
);
