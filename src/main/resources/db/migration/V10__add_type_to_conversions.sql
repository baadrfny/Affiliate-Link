ALTER TABLE affiliate_conversions
    ADD COLUMN type VARCHAR(20) NOT NULL DEFAULT 'SALE';

ALTER TABLE affiliate_conversions
    ADD CONSTRAINT chk_conversion_type CHECK (type IN ('SIGNUP', 'SALE'));

ALTER TABLE affiliate_conversions
    ALTER COLUMN type DROP DEFAULT;