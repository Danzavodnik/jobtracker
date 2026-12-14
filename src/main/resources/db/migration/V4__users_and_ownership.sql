-- Användare. "user" är ett reserverat ord i PostgreSQL, därför app_user.
CREATE TABLE app_user (
    id             BIGSERIAL PRIMARY KEY,
    email          VARCHAR(254) NOT NULL,
    password_hash  VARCHAR(255) NOT NULL,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_app_user_email UNIQUE (email)
);

-- Refresh-tokens sparas som SHA-256-hash, aldrig i klartext
CREATE TABLE refresh_token (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT      NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    token_hash  VARCHAR(64) NOT NULL,
    expires_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at  TIMESTAMP WITH TIME ZONE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_refresh_token_hash UNIQUE (token_hash)
);
CREATE INDEX idx_refresh_token_user ON refresh_token (user_id);

-- Befintlig utvecklingsdata saknar ägare och kan inte kopplas till någon användare.
-- Projektet är inte driftsatt, så den tas bort. (I ett system i produktion hade man
-- i stället migrerat datan till rätt ägare.)
DELETE FROM saved_search;      -- träffarna försvinner via ON DELETE CASCADE
DELETE FROM job_application;

-- Ägarskap: varje ansökan och sparad sökning tillhör en användare.
-- ON DELETE CASCADE gör att "radera mitt konto" tar bort all användarens data.
ALTER TABLE job_application
    ADD COLUMN owner_id BIGINT NOT NULL REFERENCES app_user (id) ON DELETE CASCADE;
ALTER TABLE saved_search
    ADD COLUMN owner_id BIGINT NOT NULL REFERENCES app_user (id) ON DELETE CASCADE;

-- Samma Platsbanken-annons får nu importeras av flera användare, men bara en gång per användare
DROP INDEX uk_job_application_external_id;
CREATE UNIQUE INDEX uk_job_application_owner_external_id ON job_application (owner_id, external_id);

CREATE INDEX idx_saved_search_owner ON saved_search (owner_id);
CREATE INDEX idx_saved_search_hit_found_at ON saved_search_hit (found_at);
