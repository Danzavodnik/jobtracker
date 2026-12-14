package se.danzavodnik.jobtracker.account.dto;

import se.danzavodnik.jobtracker.jobapplication.dto.JobApplicationResponse;
import se.danzavodnik.jobtracker.savedsearch.dto.SavedSearchHitResponse;

import java.time.Instant;
import java.util.List;

/**
 * Allt appen har sparat om en användare, i ett maskinläsbart format (GDPR: rätt till dataportabilitet).
 */
public record AccountExport(
        Instant exportedAt,
        Account account,
        List<String> skills,
        List<JobApplicationResponse> applications,
        List<SavedSearchExport> savedSearches
) {
    public record Account(String email, Instant createdAt) {}

    public record SavedSearchExport(
            String name,
            String query,
            Instant createdAt,
            Instant lastRunAt,
            List<SavedSearchHitResponse> hits
    ) {}
}
