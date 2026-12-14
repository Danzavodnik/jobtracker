package se.danzavodnik.jobtracker.report.dto;

import se.danzavodnik.jobtracker.jobapplication.ApplicationStatus;

import java.time.LocalDate;

/**
 * Ett sökt jobb, med de uppgifter man fyller i hos Arbetsförmedlingen.
 *
 * @param spontaneous true = spontanansökan, false = annonserat jobb
 */
public record ActivityReportRow(
        Long applicationId,
        LocalDate appliedAt,
        String title,
        String company,
        String location,
        boolean spontaneous,
        ApplicationStatus status,
        String url
) {}
