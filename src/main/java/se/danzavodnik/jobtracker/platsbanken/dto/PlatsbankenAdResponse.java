package se.danzavodnik.jobtracker.platsbanken.dto;

import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;

import java.time.LocalDate;

/**
 * En annons så som VÅRT API visar den för klienten.
 */
public record PlatsbankenAdResponse(
        String id,
        String title,
        String employer,
        String location,
        LocalDate deadline,
        String url,
        boolean alreadyImported
) {
    public static PlatsbankenAdResponse from(PlatsbankenAd ad, boolean alreadyImported) {
        return new PlatsbankenAdResponse(
                ad.id(),
                ad.headline(),
                ad.employerName(),
                ad.location(),
                ad.applicationDeadline() != null ? ad.applicationDeadline().toLocalDate() : null,
                ad.webpageUrl(),
                alreadyImported
        );
    }
}
