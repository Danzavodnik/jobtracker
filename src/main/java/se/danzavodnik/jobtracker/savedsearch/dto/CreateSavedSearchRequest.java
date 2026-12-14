package se.danzavodnik.jobtracker.savedsearch.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import se.danzavodnik.jobtracker.platsbanken.search.JobSearchCriteria;

import java.util.List;

/**
 * En ny bevakning. Fritext är valfri, men sökningen måste ha fritext eller minst ett filter
 * (kontrolleras i SavedSearchService). Boolean (med stort B) så att fälten kan utelämnas i JSON.
 */
public record CreateSavedSearchRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 100)
        String name,

        @Size(max = 200)
        String query,

        List<String> municipalities,
        List<String> regions,
        List<String> worktimeExtents,
        List<String> employmentTypes,
        Boolean noDrivingLicense,
        Boolean noExperience,
        Boolean remoteOnly,
        Boolean traineeOnly
) {
    /** Bara namn och fritext. */
    public CreateSavedSearchRequest(String name, String query) {
        this(name, query, null, null, null, null, null, null, null, null);
    }

    public JobSearchCriteria toCriteria() {
        return new JobSearchCriteria(query, municipalities, regions,
                Boolean.TRUE.equals(noDrivingLicense), Boolean.TRUE.equals(noExperience),
                worktimeExtents, employmentTypes,
                Boolean.TRUE.equals(remoteOnly), Boolean.TRUE.equals(traineeOnly), null, null);
    }
}
