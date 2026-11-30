# Seed Catalog

> **Status: BASELINE.** Initial data the backend must load through idempotent seed migrations
> or loaders. All of it is editable later through the admin API. The Coordinator may amend
> entries with a DECISIONS entry. Display names are given in Turkish (default) and English.
>
> Coordinates are approximate and come from the planning session's memory. Task **P3-02**,
> which seeds the landmark places, must verify each landmark position against an
> authoritative source and correct this file (with a DECISIONS entry). Task **P5-03** reuses
> the verified positions for the badge zones.

---

## 1. Place categories

Wide-area categories use `checkin.wideAreaRadiusMeters` (1000 m); the rest use
`checkin.defaultRadiusMeters` (200 m). A category stores its radius class (`WIDE` or `DEFAULT`); the radius itself comes from those two settings at runtime (P6-07, D-092).

| Code | Turkish | English | Radius class | Provider type hints |
|---|---|---|---|---|
| `HISTORIC_SITE` | Tarihi Yapı | Historic Site | default | historical landmark / historical place |
| `MUSEUM` | Müze | Museum | default | museum, art gallery |
| `ANCIENT_CITY` | Antik Kent | Ancient City | wide | archaeological site (often set by seed/admin) |
| `MONUMENT` | Anıt | Monument | default | monument, memorial |
| `PLACE_OF_WORSHIP` | Cami ve İbadethane | Place of Worship | default | mosque, church, synagogue, temple |
| `NATURAL_SITE` | Doğal Güzellik | Natural Site | wide | national park, beach, hiking area, natural feature |
| `PARK` | Park | Park | wide | park, garden |
| `RESTAURANT` | Restoran | Restaurant | default | restaurant and food types |
| `CAFE` | Kafe | Cafe | default | cafe, coffee shop, bakery |
| `SHOPPING_MALL` | Alışveriş Merkezi | Shopping Mall | wide | shopping mall |
| `UNIVERSITY` | Üniversite | University | wide | university |
| `HOTEL` | Otel | Hotel | default | hotel, lodging |
| `AIRPORT` | Havalimanı | Airport | wide | airport |
| `TRAIN_STATION` | Tren İstasyonu | Train Station | default | train station |
| `TOURIST_AREA` | Turistik Bölge | Tourist Area | wide | tourist attraction |
| `OTHER` | Diğer | Other | default | anything unmapped |

The exact provider type names must be taken from the provider's current documentation when
the mapping is implemented (task P3-02).

## 2. Point rules

| Code | Amount | Applied when |
|---|---:|---|
| `CHECKIN_BASE` | 10 | Scoring-eligible check-in |
| `FIRST_VISIT_PLACE` | 15 | First visit to the place |
| `CHECKIN_WITH_PHOTO` | 5 | Check-in created with ≥ 1 photo |
| `FIRST_VISIT_CITY` | 50 | First visit to the city |
| `FIRST_VISIT_COUNTRY` | 100 | First visit to the country |
| `BADGE_STANDARD` | 50 | Default reward of a STANDARD badge |
| `BADGE_SPECIAL` | 100 | Default reward of a SPECIAL badge |
| `CHALLENGE_COMPLETED` | per challenge | Reward defined on the challenge |
| `REVERSAL` | negative | Reverses an earlier award (BR-6.3) |

## 3. Badge collection — exactly 50 badges

`inCollection = true` for all 50. Reward points default to the tier value unless stated.

### 3.1 Landmark badges (25) — rule `LANDMARK_ZONE`, tier STANDARD

Each row also seeds a **place** (provider `SEED`) at the same coordinates so users can check
in there with no external provider. `Zone m` is the badge zone radius *and* the seeded
place's check-in radius override. Positions were verified against Wikidata and OpenStreetMap
in P3-02; Topkapı (177 m off) and Safranbolu (977 m off, the modern town centre) were corrected (D-057).

| # | Code | Turkish name | English name | Category | Province | Lat | Lng | Zone m |
|---:|---|---|---|---|---|---:|---:|---:|
| 1 | `LM_TOPKAPI` | Topkapı Sarayı | Topkapı Palace | HISTORIC_SITE | 34 | 41.0130 | 28.9840 | 400 |
| 2 | `LM_AYASOFYA` | Ayasofya | Hagia Sophia | HISTORIC_SITE | 34 | 41.0086 | 28.9802 | 250 |
| 3 | `LM_GALATA` | Galata Kulesi | Galata Tower | HISTORIC_SITE | 34 | 41.0256 | 28.9741 | 200 |
| 4 | `LM_SULTANAHMET` | Sultanahmet Camii | Blue Mosque | PLACE_OF_WORSHIP | 34 | 41.0054 | 28.9768 | 250 |
| 5 | `LM_KIZ_KULESI` | Kız Kulesi | Maiden's Tower | HISTORIC_SITE | 34 | 41.0211 | 29.0041 | 500 |
| 6 | `LM_DOLMABAHCE` | Dolmabahçe Sarayı | Dolmabahçe Palace | MUSEUM | 34 | 41.0392 | 29.0005 | 400 |
| 7 | `LM_ANITKABIR` | Anıtkabir | Anıtkabir | MONUMENT | 06 | 39.9250 | 32.8369 | 600 |
| 8 | `LM_EFES` | Efes Antik Kenti | Ephesus | ANCIENT_CITY | 35 | 37.9395 | 27.3408 | 1200 |
| 9 | `LM_GOBEKLITEPE` | Göbeklitepe | Göbeklitepe | ANCIENT_CITY | 63 | 37.2231 | 38.9225 | 600 |
| 10 | `LM_KAPADOKYA` | Kapadokya | Cappadocia | NATURAL_SITE | 50 | 38.6431 | 34.8289 | 6000 |
| 11 | `LM_PAMUKKALE` | Pamukkale | Pamukkale | NATURAL_SITE | 20 | 37.9245 | 29.1233 | 1500 |
| 12 | `LM_SUMELA` | Sümela Manastırı | Sümela Monastery | HISTORIC_SITE | 61 | 40.6900 | 39.6583 | 600 |
| 13 | `LM_NEMRUT` | Nemrut Dağı | Mount Nemrut | ANCIENT_CITY | 02 | 37.9808 | 38.7408 | 800 |
| 14 | `LM_TROYA` | Troya Antik Kenti | Troy | ANCIENT_CITY | 17 | 39.9575 | 26.2389 | 800 |
| 15 | `LM_ASPENDOS` | Aspendos | Aspendos | ANCIENT_CITY | 07 | 36.9389 | 31.1722 | 500 |
| 16 | `LM_BERGAMA` | Bergama Akropolü | Pergamon Acropolis | ANCIENT_CITY | 35 | 39.1322 | 27.1842 | 800 |
| 17 | `LM_ANI` | Ani Harabeleri | Ruins of Ani | ANCIENT_CITY | 36 | 40.5075 | 43.5728 | 1200 |
| 18 | `LM_ISHAK_PASA` | İshak Paşa Sarayı | İshak Paşa Palace | HISTORIC_SITE | 04 | 39.5206 | 44.1289 | 400 |
| 19 | `LM_MEVLANA` | Mevlana Müzesi | Mevlana Museum | MUSEUM | 42 | 37.8707 | 32.5048 | 300 |
| 20 | `LM_SELIMIYE` | Selimiye Camii | Selimiye Mosque | PLACE_OF_WORSHIP | 22 | 41.6781 | 26.5594 | 300 |
| 21 | `LM_SAFRANBOLU` | Safranbolu Çarşısı | Safranbolu Old Town | TOURIST_AREA | 78 | 41.2494 | 32.6833 | 800 |
| 22 | `LM_ZEUGMA` | Zeugma Mozaik Müzesi | Zeugma Mosaic Museum | MUSEUM | 27 | 37.0750 | 37.3856 | 300 |
| 23 | `LM_OLUDENIZ` | Ölüdeniz | Ölüdeniz | NATURAL_SITE | 48 | 36.5497 | 29.1150 | 1500 |
| 24 | `LM_UZUNGOL` | Uzungöl | Uzungöl | NATURAL_SITE | 61 | 40.6194 | 40.2931 | 1500 |
| 25 | `LM_BODRUM_KALESI` | Bodrum Kalesi | Bodrum Castle | HISTORIC_SITE | 48 | 37.0319 | 27.4296 | 300 |

### 3.2 City badges (12) — rule `CITY_VISIT(TR, province)`, tier STANDARD

| # | Code | Turkish name | English name | Province |
|---:|---|---|---|---|
| 26 | `CITY_ISTANBUL` | İstanbul | İstanbul | 34 |
| 27 | `CITY_ANKARA` | Ankara | Ankara | 06 |
| 28 | `CITY_IZMIR` | İzmir | İzmir | 35 |
| 29 | `CITY_ANTALYA` | Antalya | Antalya | 07 |
| 30 | `CITY_BURSA` | Bursa | Bursa | 16 |
| 31 | `CITY_KONYA` | Konya | Konya | 42 |
| 32 | `CITY_TRABZON` | Trabzon | Trabzon | 61 |
| 33 | `CITY_GAZIANTEP` | Gaziantep | Gaziantep | 27 |
| 34 | `CITY_EDIRNE` | Edirne | Edirne | 22 |
| 35 | `CITY_MARDIN` | Mardin | Mardin | 47 |
| 36 | `CITY_CANAKKALE` | Çanakkale | Çanakkale | 17 |
| 37 | `CITY_MUGLA` | Muğla | Muğla | 48 |

### 3.3 Achievement badges (13)

| # | Code | Turkish name | English name | Rule | Tier |
|---:|---|---|---|---|---|
| 38 | `ACH_FIRST_STEP` | İlk Adım | First Step | `FIRST_CHECKIN` | STANDARD |
| 39 | `ACH_NEW_TRAVELER` | Yeni Gezgin | New Traveler | `DISTINCT_PLACES(10)` | STANDARD |
| 40 | `ACH_EXPERIENCED_TRAVELER` | Deneyimli Gezgin | Experienced Traveler | `DISTINCT_PLACES(50)` | SPECIAL |
| 41 | `ACH_MASTER_TRAVELER` | Usta Gezgin | Master Traveler | `DISTINCT_PLACES(100)` | SPECIAL |
| 42 | `ACH_CITY_EXPLORER` | Şehir Kaşifi | City Explorer | `DISTINCT_CITIES(5)` | STANDARD |
| 43 | `ACH_ANATOLIA_EXPLORER` | Anadolu Kaşifi | Anatolia Explorer | `DISTINCT_CITIES(20)` | SPECIAL |
| 44 | `ACH_TURKEY_EXPLORER` | Türkiye Kaşifi | Turkey Explorer | `ALL_TR_PROVINCES` | SPECIAL |
| 45 | `ACH_WORLD_TRAVELER` | Dünya Gezgini | World Traveler | `DISTINCT_COUNTRIES(5)` | SPECIAL |
| 46 | `ACH_NIGHT_TRAVELER` | Gece Gezgini | Night Traveler | `NIGHT_CHECKINS(10, 21, 6)` | STANDARD |
| 47 | `ACH_PHOTOGRAPHER` | Fotoğrafçı | Photographer | `PHOTO_CHECKINS(25)` | STANDARD |
| 48 | `ACH_MUSEUM_LOVER` | Müze Kurdu | Museum Lover | `CATEGORY_DISTINCT_PLACES([MUSEUM], 10)` | STANDARD |
| 49 | `ACH_NATURE_LOVER` | Doğa Tutkunu | Nature Lover | `CATEGORY_DISTINCT_PLACES([NATURAL_SITE, PARK], 10)` | STANDARD |
| 50 | `ACH_HISTORY_BUFF` | Tarih Meraklısı | History Buff | `CATEGORY_DISTINCT_PLACES([HISTORIC_SITE, ANCIENT_CITY, MONUMENT], 10)` | STANDARD |

Badge descriptions (both languages) are written by the implementer in a consistent,
friendly tone: one sentence saying what the badge celebrates and how to earn it.

### 3.4 Monthly winner badges (outside the collection)

| Code | Turkish name pattern | English name pattern | Rule |
|---|---|---|---|
| `MONTHLY_CHAMPION` | {Ay} {Yıl} Şampiyonu | {Month} {Year} Champion | `MONTHLY_RANK(1)` |
| `MONTHLY_SECOND` | {Ay} {Yıl} İkincisi | {Month} {Year} Runner-up | `MONTHLY_RANK(2)` |
| `MONTHLY_THIRD` | {Ay} {Yıl} Üçüncüsü | {Month} {Year} Third Place | `MONTHLY_RANK(3)` |

`inCollection = false`, reward points 0, earned per month.

## 4. Turkish provinces — hometown badges and province codes

Plate code → name. These 81 rows seed the province table and the hometown badge choices
(artwork key `hometown-<code>`).

| | | | |
|---|---|---|---|
| 01 Adana | 02 Adıyaman | 03 Afyonkarahisar | 04 Ağrı |
| 05 Amasya | 06 Ankara | 07 Antalya | 08 Artvin |
| 09 Aydın | 10 Balıkesir | 11 Bilecik | 12 Bingöl |
| 13 Bitlis | 14 Bolu | 15 Burdur | 16 Bursa |
| 17 Çanakkale | 18 Çankırı | 19 Çorum | 20 Denizli |
| 21 Diyarbakır | 22 Edirne | 23 Elazığ | 24 Erzincan |
| 25 Erzurum | 26 Eskişehir | 27 Gaziantep | 28 Giresun |
| 29 Gümüşhane | 30 Hakkâri | 31 Hatay | 32 Isparta |
| 33 Mersin | 34 İstanbul | 35 İzmir | 36 Kars |
| 37 Kastamonu | 38 Kayseri | 39 Kırklareli | 40 Kırşehir |
| 41 Kocaeli | 42 Konya | 43 Kütahya | 44 Malatya |
| 45 Manisa | 46 Kahramanmaraş | 47 Mardin | 48 Muğla |
| 49 Muş | 50 Nevşehir | 51 Niğde | 52 Ordu |
| 53 Rize | 54 Sakarya | 55 Samsun | 56 Siirt |
| 57 Sinop | 58 Sivas | 59 Tekirdağ | 60 Tokat |
| 61 Trabzon | 62 Tunceli | 63 Şanlıurfa | 64 Uşak |
| 65 Van | 66 Yozgat | 67 Zonguldak | 68 Aksaray |
| 69 Bayburt | 70 Karaman | 71 Kırıkkale | 72 Batman |
| 73 Şırnak | 74 Bartın | 75 Ardahan | 76 Iğdır |
| 77 Yalova | 78 Karabük | 79 Kilis | 80 Osmaniye |
| 81 Düzce | | | |

Province matching from provider data must be accent- and case-insensitive and tolerate
common alternative spellings (for example "Istanbul"/"İstanbul", "Afyon"/"Afyonkarahisar",
"Urfa"/"Şanlıurfa", "Maraş"/"Kahramanmaraş", "İçel"/"Mersin").

## 5. Challenge templates

All recur `MONTHLY`. One instance per template is generated for each calendar month.

| Code | Turkish name | English name | Rule | Reward points |
|---|---|---|---|---:|
| `NIGHT_TRAVELER` | Gece Gezgini | Night Traveler | `CHECKINS_IN_HOURS(3, 21, 6)` | 100 |
| `DAY_TRAVELER` | Gündüz Gezgini | Day Traveler | `CHECKINS_IN_HOURS(5, 6, 18)` | 75 |
| `PHOTO_CHECKIN` | Fotoğraflı Check-in | Photo Check-in | `PHOTO_CHECKINS(5)` | 75 |
| `MARATHON_3` | 3 Günlük Maraton | 3-Day Marathon | `CONSECUTIVE_DAYS(3)` | 100 |
| `BADGE_COMPLETION` | Rozet Tamamlama | Badge Completion | `BADGES_EARNED(3)` | 150 |
| `WEEKEND_TRAVELER` | Hafta Sonu Gezgini | Weekend Traveler | `WEEKEND_CHECKINS(4)` | 75 |
| `MUSEUM_EXPLORER` | Müze Kaşifi | Museum Explorer | `CATEGORY_DISTINCT_PLACES([MUSEUM], 3)` | 100 |
| `HISTORIC_HUNTER` | Tarihi Mekân Avcısı | Historic Site Hunter | `CATEGORY_DISTINCT_PLACES([HISTORIC_SITE, ANCIENT_CITY, MONUMENT], 5)` | 125 |
| `MARATHON_7` | 7 Günlük Maraton | 7-Day Marathon | `CONSECUTIVE_DAYS(7)` | 250 |
| `NEW_CITIES` | Yeni Şehirler | New Cities | `NEW_CITIES(2)` | 150 |
| `NATURE_EXPLORER` | Doğa Kaşifi | Nature Explorer | `CATEGORY_DISTINCT_PLACES([NATURAL_SITE, PARK], 3)` | 100 |
| `MONTHLY_20` | Aylık 20 Check-in | 20 Check-ins This Month | `TOTAL_CHECKINS(20)` | 200 |

No template has a reward badge initially; the field exists for admin use.

## 6. Other seed values

- **Reserved usernames:** `admin`, `administrator`, `gezgin`, `traveler`, `support`, `destek`,
  `help`, `yardim`, `root`, `system`, `moderator`, `official`, `api`, `null`, `undefined`.
- **Report reasons:** `SPAM`, `INAPPROPRIATE`, `HARASSMENT`, `FAKE`, `OTHER`.
- **Notification types:** see BR-15.1. All push preferences default to on.
- **Supported languages:** `tr` (default), `en`.
- **Development-only demo data** (never loaded in production profile): a few demo users,
  follows, check-ins at seeded landmarks, likes and comments, so lists are not empty during
  development and API smoke tests.
