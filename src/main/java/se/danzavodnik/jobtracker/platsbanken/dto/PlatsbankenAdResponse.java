package se.danzavodnik.jobtracker.platsbanken.dto;

import se.danzavodnik.jobtracker.matching.MatchResult;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * En annons så som VÅRT API visar den för klienten.
 * matchScore och matchedSkills är null om användaren inte har angett några färdigheter.
 * Övriga fält kan vara null om arbetsgivaren inte har fyllt i dem.
 */
public record PlatsbankenAdResponse(
        String id,
        String title,
        String employer,
        String location,
        String region,
        String occupation,
        String scope,
        String employmentType,
        Boolean drivingLicenseRequired,
        Boolean experienceRequired,
        LocalDateTime published,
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
                ad.workplaceAddress() != null ? ad.workplaceAddress().region() : null,
                ad.occupationLabel(),
                ad.scopeDescription(),
                ad.employmentTypeLabel(),
                ad.drivingLicenseRequired(),
                ad.experienceRequired(),
                ad.publicationDate(),
                ad.applicationDeadline() != null ? ad.applicationDeadline().toLocalDate() : null,
                ad.webpageUrl(),
                alreadyImported,
                match != null ? match.score() : null,
                match != null ? match.matchedSkills() : null
        );
    }
}
