package se.danzavodnik.jobtracker.savedsearch.dto;

import se.danzavodnik.jobtracker.savedsearch.SavedSearch;

import java.time.Instant;

public record SavedSearchResponse(
        Long id,
        String name,
        String query,
        Instant lastRunAt,
        Instant createdAt,
        long unseenHits
) {
    public static SavedSearchResponse from(SavedSearch savedSearch, long unseenHits) {
        return new SavedSearchResponse(
                savedSearch.getId(),
                savedSearch.getName(),
                savedSearch.getQuery(),
                savedSearch.getLastRunAt(),
                savedSearch.getCreatedAt(),
                unseenHits
        );
    }
}
