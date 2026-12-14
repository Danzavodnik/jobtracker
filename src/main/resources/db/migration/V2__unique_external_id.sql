-- Samma Platsbanken-annons får bara importeras en gång.
-- PostgreSQL tillåter flera NULL i ett unikt index, så manuellt tillagda ansökningar påverkas inte.
CREATE UNIQUE INDEX uk_job_application_external_id ON job_application (external_id);
