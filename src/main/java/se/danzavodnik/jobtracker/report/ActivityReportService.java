package se.danzavodnik.jobtracker.report;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.danzavodnik.jobtracker.jobapplication.ApplicationSource;
import se.danzavodnik.jobtracker.jobapplication.ApplicationStatus;
import se.danzavodnik.jobtracker.jobapplication.JobApplication;
import se.danzavodnik.jobtracker.jobapplication.JobApplicationRepository;
import se.danzavodnik.jobtracker.report.dto.ActivityReport;
import se.danzavodnik.jobtracker.report.dto.ActivityReportRow;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/**
 * Sammanställer sökta jobb per månad. Appen kan inte skicka in rapporten själv – det kräver
 * inloggning med e-legitimation hos Arbetsförmedlingen – men den ger användaren allt som ska fyllas i.
 */
@Service
@Transactional(readOnly = true)
public class ActivityReportService {

    private static final ZoneId SWEDEN = ZoneId.of("Europe/Stockholm");
    private static final YearMonth EARLIEST = YearMonth.of(2000, 1);

    // Tecken som får ett kalkylprogram att tolka en cell som en formel
    private static final String FORMULA_START = "=+-@\t\r";

    private static final Map<ApplicationStatus, String> STATUS_LABELS = Map.of(
            ApplicationStatus.INTERESTED, "Intresserad",
            ApplicationStatus.APPLIED, "Sökt",
            ApplicationStatus.INTERVIEW, "Intervju",
            ApplicationStatus.OFFER, "Erbjudande",
            ApplicationStatus.REJECTED, "Avslag");

    private final JobApplicationRepository repository;
    private final Clock clock;

    public ActivityReportService(JobApplicationRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * @param month "2026-12", eller null för innevarande månad
     */
    public ActivityReport report(Long ownerId, String month) {
        YearMonth yearMonth = parseMonth(month);
        List<ActivityReportRow> rows = repository
                .findByOwnerIdAndAppliedAtBetweenOrderByAppliedAtAscIdAsc(
                        ownerId, yearMonth.atDay(1), yearMonth.atEndOfMonth())
                .stream()
                .map(ActivityReportService::toRow)
                .toList();

        int spontaneous = (int) rows.stream().filter(ActivityReportRow::spontaneous).count();
        YearMonth submitMonth = yearMonth.plusMonths(1);

        return new ActivityReport(
                yearMonth.toString(),
                submitMonth.atDay(1),
                submitMonth.atDay(14),
                rows.size(),
                rows.size() - spontaneous,
                spontaneous,
                rows);
    }

    /**
     * Samma rapport som CSV, för Excel. Semikolon som avgränsare eftersom svenska Excel använder
     * komma som decimaltecken, och en BOM först så att Excel läser filen som UTF-8 (annars blir ö till Ã¶).
     */
    public CsvReport reportAsCsv(Long ownerId, String month) {
        ActivityReport report = report(ownerId, month);
        StringBuilder csv = new StringBuilder("﻿");
        csv.append("Datum;Tjänst;Arbetsgivare;Ort;Typ;Status;Länk\r\n");
        for (ActivityReportRow row : report.rows()) {
            csv.append(String.join(";",
                    cell(row.appliedAt().toString()),
                    cell(row.title()),
                    cell(row.company()),
                    cell(row.location()),
                    cell(row.spontaneous() ? "Spontanansökan" : "Annonserat jobb"),
                    cell(STATUS_LABELS.get(row.status())),
                    cell(row.url())));
            csv.append("\r\n");
        }
        return new CsvReport(report.month(), csv.toString());
    }

    /** CSV-innehållet och vilken månad det gäller (för filnamnet). */
    public record CsvReport(String month, String content) {}

    YearMonth parseMonth(String month) {
        YearMonth current = YearMonth.now(clock.withZone(SWEDEN));
        if (month == null || month.isBlank()) {
            return current;
        }
        try {
            YearMonth parsed = YearMonth.parse(month.trim());
            if (parsed.isBefore(EARLIEST) || parsed.isAfter(current)) {
                throw new InvalidActivityReportException("Month must be between " + EARLIEST + " and " + current);
            }
            return parsed;
        } catch (DateTimeParseException e) {
            throw new InvalidActivityReportException("Month must be in the format YYYY-MM, e.g. " + current);
        }
    }

    private static ActivityReportRow toRow(JobApplication application) {
        return new ActivityReportRow(
                application.getId(),
                application.getAppliedAt(),
                application.getTitle(),
                application.getCompany(),
                application.getLocation(),
                application.getSource() == ApplicationSource.SPONTANEOUS,
                application.getStatus(),
                application.getUrl());
    }

    /**
     * En säker CSV-cell:
     * - citattecken dubbleras och hela cellen omges av citattecken (så att ; och radbrytningar i texten fungerar)
     * - text som börjar med =, +, - eller @ får en apostrof först. Annars kan en annonsrubrik som
     *   "=HYPERLINK(...)" köras som en formel när filen öppnas i Excel ("CSV injection").
     */
    static String cell(String value) {
        if (value == null) {
            return "\"\"";
        }
        String safe = !value.isEmpty() && FORMULA_START.indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }
}
