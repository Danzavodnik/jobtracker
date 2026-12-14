package se.danzavodnik.jobtracker.platsbanken.dto;

import se.danzavodnik.jobtracker.matching.MatchResult;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;

import java.time.LocalDate;
import java.util.List;

/**
 * En annons så som VÅRT API visar den för klienten.
 * matchScore och matchedSkills är null om användaren inte har angett några färdigheter.
 */
public record PlatsbankenAdResponse(
        String id,
        String title,
        String employer,
        String location,
        LocalDate deadline,
        String url,
        boolean alreadyImported,
        Integer matchScore,
        List<String> matchedSkills
) {
    public static PlatsbankenAdResponse from(PlatsbankenAd ad, boolean alreadyImported, MatchResult match) {
        return new PlatsbankenAdResponse(
                ad.id(),
                ad.headline(),
                ad.employerName(),
                ad.location(),
                ad.applicationDeadline() != null ? ad.applicationDeadline().toLocalDate() : null,
                ad.webpageUrl(),
                alreadyImported,
                match != null ? match.score() : null,
                match != null ? match.matchedSkills() : null
        );
    }
}
