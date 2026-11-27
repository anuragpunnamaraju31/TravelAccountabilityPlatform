-- Phase 6: verifiable task completion and destination coordinates.
-- V1-V3 are never edited; the INR default is applied in application code (Trip.currencyCode),
-- so existing rows keep the currency they were created with.

ALTER TABLE tasks ADD COLUMN verification_reference VARCHAR(255) NULL;
ALTER TABLE tasks ADD COLUMN verified_at TIMESTAMP NULL;

ALTER TABLE trips ADD COLUMN destination_lat DOUBLE NULL;
ALTER TABLE trips ADD COLUMN destination_lng DOUBLE NULL;
