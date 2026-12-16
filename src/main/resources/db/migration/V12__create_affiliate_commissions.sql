-- ============================================
-- V12: Evolve affiliate_commissions to the US3/US4 schema.
--
-- V8 already created affiliate_commissions and V9 converted click_id to UUID,
-- so this migration must NOT create the table again. It alters the existing
-- table in place and backfills the new ownership columns from the
-- click/conversion -> affiliate_link -> participation chain.
-- ============================================

-- 1. New ownership/decision columns (nullable while backfilling).
ALTER TABLE affiliate_commissions
    ADD COLUMN campaign_id BIGINT,
    ADD COLUMN publisher_id BIGINT,
    ADD COLUMN reason VARCHAR(500);


-- 2. Backfill ownership for click-based commissions.
UPDATE affiliate_commissions c
SET campaign_id  = p.campaign_id,
    publisher_id = p.publisher_id
FROM affiliate_clicks cl
         JOIN affiliate_links l ON l.id = cl.affiliate_link_id
         JOIN affiliate_participations p ON p.id = l.participation_id
WHERE c.click_id = cl.id
  AND c.campaign_id IS NULL;


-- 3. Backfill ownership for conversion-based commissions.
UPDATE affiliate_commissions c
SET campaign_id  = p.campaign_id,
    publisher_id = p.publisher_id
FROM affiliate_conversions cv
         JOIN affiliate_clicks cl ON cl.id = cv.click_id
         JOIN affiliate_links l ON l.id = cl.affiliate_link_id
         JOIN affiliate_participations p ON p.id = l.participation_id
WHERE c.conversion_id = cv.id
  AND c.campaign_id IS NULL;


-- 4. Enforce ownership. If an orphaned commission cannot be resolved the
--    ALTER fails and the whole migration rolls back, so no data is dropped.
ALTER TABLE affiliate_commissions
    ALTER COLUMN campaign_id SET NOT NULL,
    ALTER COLUMN publisher_id SET NOT NULL;


-- 5. Translate the old status vocabulary to the new one.
UPDATE affiliate_commissions
SET status = CASE status
                 WHEN 'PENDING' THEN 'EN_ATTENTE'
                 WHEN 'APPROVED' THEN 'VALIDEE'
                 WHEN 'REJECTED' THEN 'REFUSEE'
                 ELSE status
    END
WHERE status IN ('PENDING', 'APPROVED', 'REJECTED');


-- 6. Remove the old payout_model design (payout model now lives on campaign).
ALTER TABLE affiliate_commissions
    DROP CONSTRAINT chk_commission_payout_source,
    DROP CONSTRAINT chk_commission_payout_model,
    DROP CONSTRAINT chk_commission_status;

ALTER TABLE affiliate_commissions
    DROP COLUMN payout_model,
    DROP COLUMN reviewed_at;


-- 7. New status default and constraints.
ALTER TABLE affiliate_commissions
    ALTER COLUMN status SET DEFAULT 'EN_ATTENTE';

ALTER TABLE affiliate_commissions
    ADD CONSTRAINT chk_commission_status
        CHECK (status IN ('EN_ATTENTE', 'VALIDEE', 'REFUSEE')),
    ADD CONSTRAINT chk_commission_source
        CHECK (
            (conversion_id IS NOT NULL AND click_id IS NULL)
                OR
            (conversion_id IS NULL AND click_id IS NOT NULL)
            );


-- 8. Ownership indexes (idx_commissions_status already exists from V8).
CREATE INDEX idx_commissions_campaign
    ON affiliate_commissions(campaign_id);

CREATE INDEX idx_commissions_publisher
    ON affiliate_commissions(publisher_id);
