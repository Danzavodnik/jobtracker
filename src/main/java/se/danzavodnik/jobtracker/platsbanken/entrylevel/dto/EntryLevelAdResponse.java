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

    /** "100%", "80–100%", "Heltid" eller null om inget är angivet. */
    static String describeScope(PlatsbankenAd ad) {
        Integer min = ad.scopeMin();
        Integer max = ad.scopeMax();
        if (min != null && max != null) {
            return min.equals(max) ? max + "%" : min + "–" + max + "%";
        }
        if (max != null) {
            return max + "%";
        }
        if (min != null) {
            return "minst " + min + "%";
        }
        return ad.workingHoursLabel();
    }
}
