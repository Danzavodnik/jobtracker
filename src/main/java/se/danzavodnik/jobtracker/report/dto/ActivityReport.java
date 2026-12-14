package se.danzavodnik.jobtracker.report.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Underlag till Arbetsförmedlingens aktivitetsrapport: alla jobb som söktes under en månad.
 *
 * @param month           månaden i formatet 2026-12
 * @param submitFrom      första dagen rapporten för månaden kan lämnas in (den 1:a månaden efter)
 * @param submitTo        sista dagen (den 14:e månaden efter)
 * @param advertisedCount antal sökta jobb som var annonserade
 * @param spontaneousCount antal spontanansökningar
 */
public record ActivityReport(
        String month,
        LocalDate submitFrom,
        LocalDate submitTo,
        int total,
        int advertisedCount,
        int spontaneousCount,
        List<ActivityReportRow> rows
) {}
