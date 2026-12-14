package se.danzavodnik.jobtracker.savedsearch.dto;

import se.danzavodnik.jobtracker.savedsearch.SavedSearchHit;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record SavedSearchHitResponse(
        Long id,
        String adId,
        String title,
        String employer,
        String location,
        LocalDate deadline,
        String url,
        LocalDateTime published,
        boolean seen,
        Instant foundAt
) {
    public static SavedSearchHitResponse from(SavedSearchHit hit) {
        return new SavedSearchHitResponse(
                hit.getId(),
                hit.getAdId(),
                hit.getTitle(),
                hit.getEmployer(),
                hit.getLocation(),
                hit.getDeadline(),
                hit.getUrl(),
                hit.getPublishedAt(),
                hit.isSeen(),
                hit.getFoundAt()
        );
    }
}
