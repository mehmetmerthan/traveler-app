-- Seeded landmark places (BR-18.7, SEED_CATALOG section 3.1, D-017). Provider SEED, external id = the landmark code
-- (the badge catalog of P5-03 and the zone check find a landmark by it). The place id is derived from the code so the
-- migration is deterministic. The check-in radius override is the landmark zone radius. Positions were verified against
-- Wikidata and OpenStreetMap in P3-02; two were corrected (LM_TOPKAPI, LM_SAFRANBOLU, see DECISIONS).
-- name_normalized and search_text are the TextFolding forms (a test compares them with the Java function).
INSERT INTO place (id, provider, external_id, name, name_normalized, search_text, category_code, latitude, longitude,
                   province_code, admin_area, locality, country_code, checkin_radius_m, created_at)
SELECT md5('gezgin-seed-place:' || v.code)::uuid, 'SEED', v.code, v.name, v.name_normalized, v.search_text,
       v.category_code, v.latitude, v.longitude, v.province_code, p.name, v.locality, 'TR', v.zone_m, now()
FROM (VALUES
    ('LM_TOPKAPI', 'Topkapı Sarayı', 'topkapi sarayi', 'topkapi sarayi topkapi palace fatih', 'HISTORIC_SITE', 41.013, 28.984, '34', 'Fatih', 400),
    ('LM_AYASOFYA', 'Ayasofya', 'ayasofya', 'ayasofya hagia sophia fatih', 'HISTORIC_SITE', 41.0086, 28.9802, '34', 'Fatih', 250),
    ('LM_GALATA', 'Galata Kulesi', 'galata kulesi', 'galata kulesi galata tower beyoglu', 'HISTORIC_SITE', 41.0256, 28.9741, '34', 'Beyoğlu', 200),
    ('LM_SULTANAHMET', 'Sultanahmet Camii', 'sultanahmet camii', 'sultanahmet camii blue mosque fatih', 'PLACE_OF_WORSHIP', 41.0054, 28.9768, '34', 'Fatih', 250),
    ('LM_KIZ_KULESI', 'Kız Kulesi', 'kiz kulesi', 'kiz kulesi maiden''s tower uskudar', 'HISTORIC_SITE', 41.0211, 29.0041, '34', 'Üsküdar', 500),
    ('LM_DOLMABAHCE', 'Dolmabahçe Sarayı', 'dolmabahce sarayi', 'dolmabahce sarayi dolmabahce palace besiktas', 'MUSEUM', 41.0392, 29.0005, '34', 'Beşiktaş', 400),
    ('LM_ANITKABIR', 'Anıtkabir', 'anitkabir', 'anitkabir anitkabir cankaya', 'MONUMENT', 39.925, 32.8369, '06', 'Çankaya', 600),
    ('LM_EFES', 'Efes Antik Kenti', 'efes antik kenti', 'efes antik kenti ephesus selcuk', 'ANCIENT_CITY', 37.9395, 27.3408, '35', 'Selçuk', 1200),
    ('LM_GOBEKLITEPE', 'Göbeklitepe', 'gobeklitepe', 'gobeklitepe gobeklitepe haliliye', 'ANCIENT_CITY', 37.2231, 38.9225, '63', 'Haliliye', 600),
    ('LM_KAPADOKYA', 'Kapadokya', 'kapadokya', 'kapadokya cappadocia goreme', 'NATURAL_SITE', 38.6431, 34.8289, '50', 'Göreme', 6000),
    ('LM_PAMUKKALE', 'Pamukkale', 'pamukkale', 'pamukkale pamukkale pamukkale', 'NATURAL_SITE', 37.9245, 29.1233, '20', 'Pamukkale', 1500),
    ('LM_SUMELA', 'Sümela Manastırı', 'sumela manastiri', 'sumela manastiri sumela monastery macka', 'HISTORIC_SITE', 40.69, 39.6583, '61', 'Maçka', 600),
    ('LM_NEMRUT', 'Nemrut Dağı', 'nemrut dagi', 'nemrut dagi mount nemrut kahta', 'ANCIENT_CITY', 37.9808, 38.7408, '02', 'Kâhta', 800),
    ('LM_TROYA', 'Troya Antik Kenti', 'troya antik kenti', 'troya antik kenti troy canakkale merkez', 'ANCIENT_CITY', 39.9575, 26.2389, '17', 'Çanakkale Merkez', 800),
    ('LM_ASPENDOS', 'Aspendos', 'aspendos', 'aspendos aspendos serik', 'ANCIENT_CITY', 36.9389, 31.1722, '07', 'Serik', 500),
    ('LM_BERGAMA', 'Bergama Akropolü', 'bergama akropolu', 'bergama akropolu pergamon acropolis bergama', 'ANCIENT_CITY', 39.1322, 27.1842, '35', 'Bergama', 800),
    ('LM_ANI', 'Ani Harabeleri', 'ani harabeleri', 'ani harabeleri ruins of ani kars merkez', 'ANCIENT_CITY', 40.5075, 43.5728, '36', 'Kars Merkez', 1200),
    ('LM_ISHAK_PASA', 'İshak Paşa Sarayı', 'ishak pasa sarayi', 'ishak pasa sarayi ishak pasa palace dogubayazit', 'HISTORIC_SITE', 39.5206, 44.1289, '04', 'Doğubayazıt', 400),
    ('LM_MEVLANA', 'Mevlana Müzesi', 'mevlana muzesi', 'mevlana muzesi mevlana museum karatay', 'MUSEUM', 37.8707, 32.5048, '42', 'Karatay', 300),
    ('LM_SELIMIYE', 'Selimiye Camii', 'selimiye camii', 'selimiye camii selimiye mosque edirne merkez', 'PLACE_OF_WORSHIP', 41.6781, 26.5594, '22', 'Edirne Merkez', 300),
    ('LM_SAFRANBOLU', 'Safranbolu Çarşısı', 'safranbolu carsisi', 'safranbolu carsisi safranbolu old town safranbolu', 'TOURIST_AREA', 41.2494, 32.6833, '78', 'Safranbolu', 800),
    ('LM_ZEUGMA', 'Zeugma Mozaik Müzesi', 'zeugma mozaik muzesi', 'zeugma mozaik muzesi zeugma mosaic museum sehitkamil', 'MUSEUM', 37.075, 37.3856, '27', 'Şehitkamil', 300),
    ('LM_OLUDENIZ', 'Ölüdeniz', 'oludeniz', 'oludeniz oludeniz fethiye', 'NATURAL_SITE', 36.5497, 29.115, '48', 'Fethiye', 1500),
    ('LM_UZUNGOL', 'Uzungöl', 'uzungol', 'uzungol uzungol caykara', 'NATURAL_SITE', 40.6194, 40.2931, '61', 'Çaykara', 1500),
    ('LM_BODRUM_KALESI', 'Bodrum Kalesi', 'bodrum kalesi', 'bodrum kalesi bodrum castle bodrum', 'HISTORIC_SITE', 37.0319, 27.4296, '48', 'Bodrum', 300)
) AS v (code, name, name_normalized, search_text, category_code, latitude, longitude, province_code, locality, zone_m)
JOIN province p ON p.code = v.province_code
ON CONFLICT DO NOTHING;
