-- ============================================
-- V9: Change affiliate click identifiers to UUID
--
-- US2 requires click ids to be UUIDs, but V8 created
-- affiliate_clicks.id (and the click_id foreign keys) as BIGINT.
-- This migration converts all three columns consistently so that
-- existing data and referential integrity are preserved.
-- ============================================

-- 1. Drop the foreign keys that reference affiliate_clicks.id.

ALTER TABLE affiliate_conversions
    DROP CONSTRAINT fk_conversions_click;

ALTER TABLE affiliate_commissions
    DROP CONSTRAINT fk_commissions_click;


-- 2. affiliate_clicks.id: BIGINT IDENTITY -> UUID.
--    md5(...)::uuid is a deterministic mapping applied identically to the
--    referencing columns below, so existing parent/child rows keep pointing
--    at each other.

ALTER TABLE affiliate_clicks
    ALTER COLUMN id DROP IDENTITY IF EXISTS;

ALTER TABLE affiliate_clicks
    ALTER COLUMN id TYPE UUID
    USING md5(id::text)::uuid;


-- 3. Convert the referencing columns with the same mapping.
--    (affiliate_commissions.click_id is nullable; md5(NULL) yields NULL.)

ALTER TABLE affiliate_conversions
    ALTER COLUMN click_id TYPE UUID
    USING md5(click_id::text)::uuid;

ALTER TABLE affiliate_commissions
    ALTER COLUMN click_id TYPE UUID
    USING md5(click_id::text)::uuid;


-- 4. Recreate the foreign keys now that both sides are UUID.

ALTER TABLE affiliate_conversions
    ADD CONSTRAINT fk_conversions_click
        FOREIGN KEY (click_id)
            REFERENCES affiliate_clicks(id);

ALTER TABLE affiliate_commissions
    ADD CONSTRAINT fk_commissions_click
        FOREIGN KEY (click_id)
            REFERENCES affiliate_clicks(id);
