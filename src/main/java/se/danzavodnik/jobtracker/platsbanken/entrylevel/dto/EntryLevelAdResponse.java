package se.danzavodnik.jobtracker.platsbanken.entrylevel.dto;

import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;
import se.danzavodnik.jobtracker.platsbanken.entrylevel.AdWarning;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record EntryLevelAdResponse(
        String id,
        String title,
        String employer,
        String location,
        String occupation,
        String scope,
        String employmentType,
        LocalDate deadline,
        LocalDateTime published,
        String url,
        List<AdWarning> warnings,
        boolean alreadyImported
) {
    public static EntryLevelAdResponse from(PlatsbankenAd ad, List<AdWarning> warnings, boolean alreadyImported) {
        return new EntryLevelAdResponse(
                ad.id(),
                ad.headline(),
                ad.employerName(),
                ad.location(),
                ad.occupationLabel(),
                describeScope(ad),
                ad.employmentTypeLabel(),
                ad.applicationDeadline() != null ? ad.applicationDeadline().toLocalDate() : null,
                ad.publicationDate(),
                ad.webpageUrl(),
                warnings,
                alreadyImported
        );
    }

    /** Behålls för bakåtkompatibilitet med testerna; logiken finns nu i PlatsbankenAd. */
    static String describeScope(PlatsbankenAd ad) {
        return ad.scopeDescription();
    }
}
