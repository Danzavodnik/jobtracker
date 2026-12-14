-- Sökdatum för aktivitetsrapporten
ALTER TABLE job_application ADD COLUMN applied_at DATE;

-- Befintliga ansökningar som redan är sökta får ett ungefärligt datum: senaste ändringen
UPDATE job_application
SET applied_at = CAST(updated_at AT TIME ZONE 'Europe/Stockholm' AS DATE)
WHERE status <> 'INTERESTED';

-- Rapporten hämtar en användares sökta jobb per månad
CREATE INDEX idx_job_application_owner_applied ON job_application (owner_id, applied_at);

-- Bevakningar kan nu ha filter, och fritext blir valfri
ALTER TABLE saved_search ALTER COLUMN query DROP NOT NULL;
ALTER TABLE saved_search ADD COLUMN municipalities     VARCHAR(1000);
ALTER TABLE saved_search ADD COLUMN regions            VARCHAR(1000);
ALTER TABLE saved_search ADD COLUMN worktime_extents   VARCHAR(500);
ALTER TABLE saved_search ADD COLUMN employment_types   VARCHAR(500);
ALTER TABLE saved_search ADD COLUMN no_driving_license BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE saved_search ADD COLUMN no_experience      BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE saved_search ADD COLUMN remote_only        BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE saved_search ADD COLUMN trainee_only       BOOLEAN NOT NULL DEFAULT FALSE;

-- När annonsen publicerades i Platsbanken (svensk tid, utan tidszon)
ALTER TABLE saved_search_hit ADD COLUMN published_at TIMESTAMP;
