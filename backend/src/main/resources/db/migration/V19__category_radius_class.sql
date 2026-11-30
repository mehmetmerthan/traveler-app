-- Check-in radius classes (BR-2, ABU-2): a category no longer carries a fixed radius. Its class says which setting decides:
-- WIDE uses checkin.wideAreaRadiusMeters, DEFAULT uses checkin.defaultRadiusMeters (SEED_CATALOG section 1). The effective
-- radius is place override, else the category's fixed radius (checkin_radius_m), else the setting of the class.
-- Upgrade rule: the class comes from the old value (1000 gives WIDE, anything else DEFAULT). The seeded values 200 and 1000
-- become NULL so the settings decide (every effective radius stays 200 or 1000 with the default settings); any other value
-- (a hand-edited radius in a non-seeded database) is kept as the category's fixed radius.
ALTER TABLE place_category
    ADD COLUMN radius_class VARCHAR(8) NOT NULL DEFAULT 'DEFAULT' CHECK (radius_class IN ('DEFAULT', 'WIDE'));

UPDATE place_category SET radius_class = 'WIDE' WHERE checkin_radius_m = 1000;
UPDATE place_category SET checkin_radius_m = NULL WHERE checkin_radius_m IN (200, 1000);
