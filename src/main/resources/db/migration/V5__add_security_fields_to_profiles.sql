ALTER TABLE profile_profiles
    ADD COLUMN password VARCHAR(255),
    ADD COLUMN role VARCHAR(20);

UPDATE profile_profiles
SET role = 'PUBLISHER'
WHERE id IN (SELECT id FROM profile_publishers);

UPDATE profile_profiles
SET role = 'ADVERTISER'
WHERE id IN (SELECT id FROM profile_advertisers);

ALTER TABLE profile_profiles
    ALTER COLUMN role SET NOT NULL;