package se.danzavodnik.jobtracker.savedsearch.dto;

import se.danzavodnik.jobtracker.savedsearch.SavedSearch;

import java.time.Instant;
import java.util.List;

public record SavedSearchResponse(
        Long id,
        String name,
        String query,
        List<String> municipalities,
        List<String> regions,
        List<String> worktimeExtents,
        List<String> employmentTypes,
        boolean noDrivingLicense,
        boolean noExperience,
        boolean remoteOnly,
        boolean traineeOnly,
        Instant lastRunAt,
        Instant createdAt,
        long unseenHits
) {
    public static SavedSearchResponse from(SavedSearch savedSearch, long unseenHits) {
        return new SavedSearchResponse(
                savedSearch.getId(),
                savedSearch.getName(),
                savedSearch.getQuery(),
                savedSearch.getMunicipalities(),
                savedSearch.getRegions(),
                savedSearch.getWorktimeExtents(),
                savedSearch.getEmploymentTypes(),
                savedSearch.isNoDrivingLicense(),
                savedSearch.isNoExperience(),
                savedSearch.isRemoteOnly(),
                savedSearch.isTraineeOnly(),
                savedSearch.getLastRunAt(),
                savedSearch.getCreatedAt(),
                unseenHits
        );
    }
}
