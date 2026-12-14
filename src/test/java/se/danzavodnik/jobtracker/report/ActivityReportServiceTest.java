package se.danzavodnik.jobtracker.report;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.danzavodnik.jobtracker.jobapplication.ApplicationSource;
import se.danzavodnik.jobtracker.jobapplication.ApplicationStatus;
import se.danzavodnik.jobtracker.jobapplication.JobApplication;
import se.danzavodnik.jobtracker.jobapplication.JobApplicationRepository;
import se.danzavodnik.jobtracker.report.dto.ActivityReport;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ActivityReportServiceTest {

    private static final Long OWNER = 1L;
    // 23:30 UTC den 30 november är redan december i Sverige
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-30T23:30:00Z"), ZoneOffset.UTC);

    @Mock
    private JobApplicationRepository repository;

    private ActivityReportService service;

    @BeforeEach
    void setUp() {
        service = new ActivityReportService(repository, CLOCK);
    }

    private static JobApplication applied(String title, ApplicationSource source, LocalDate date) {
        JobApplication application = new JobApplication(OWNER, title, "Exempel AB", source);
        application.changeStatus(ApplicationStatus.APPLIED, date);
        application.setLocation("Uppsala");
        return application;
    }

    @Test
    void report_countsAdvertisedAndSpontaneousApplications_andGivesTheSubmissionPeriod() {
        when(repository.findByOwnerIdAndAppliedAtBetweenOrderByAppliedAtAscIdAsc(
                OWNER, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                .thenReturn(List.of(
                        applied("Lagerarbetare", ApplicationSource.PLATSBANKEN, LocalDate.of(2026, 11, 3)),
                        applied("Butiksbiträde", ApplicationSource.SPONTANEOUS, LocalDate.of(2026, 11, 5))));

        ActivityReport report = service.report(OWNER, "2026-11");

        assertThat(report.month()).isEqualTo("2026-11");
        assertThat(report.total()).isEqualTo(2);
        assertThat(report.advertisedCount()).isEqualTo(1);
        assertThat(report.spontaneousCount()).isEqualTo(1);
        assertThat(report.submitFrom()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(report.submitTo()).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(report.rows().get(1).spontaneous()).isTrue();
    }

    @Test
    void month_defaultsToTheCurrentMonthInSwedishTime() {
        assertThat(service.parseMonth(null)).isEqualTo(YearMonth.of(2026, 12));
    }

    @Test
    void month_mustBeValidAndNotInTheFuture() {
        assertThatThrownBy(() -> service.parseMonth("december")).isInstanceOf(InvalidActivityReportException.class);
        assertThatThrownBy(() -> service.parseMonth("2027-01")).isInstanceOf(InvalidActivityReportException.class);
        assertThatThrownBy(() -> service.parseMonth("1999-12")).isInstanceOf(InvalidActivityReportException.class);
    }

    @Test
    void csv_hasBomHeaderAndSemicolonSeparatedRows() {
        when(repository.findByOwnerIdAndAppliedAtBetweenOrderByAppliedAtAscIdAsc(
                OWNER, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                .thenReturn(List.of(applied("Lagerarbetare; natt", ApplicationSource.PLATSBANKEN, LocalDate.of(2026, 11, 3))));

        ActivityReportService.CsvReport csv = service.reportAsCsv(OWNER, "2026-11");

        assertThat(csv.month()).isEqualTo("2026-11");
        assertThat(csv.content()).startsWith("﻿Datum;Tjänst;Arbetsgivare;Ort;Typ;Status;Länk\r\n");
        assertThat(csv.content()).contains(
                "\"2026-11-03\";\"Lagerarbetare; natt\";\"Exempel AB\";\"Uppsala\";\"Annonserat jobb\";\"Sökt\";\"\"");
    }

    @Test
    void csvCell_escapesQuotes_andNeutralisesFormulas() {
        assertThat(ActivityReportService.cell("Säljare \"Stjärna\"")).isEqualTo("\"Säljare \"\"Stjärna\"\"\"");
        assertThat(ActivityReportService.cell("=HYPERLINK(\"http://evil\")")).startsWith("\"'=HYPERLINK");
        assertThat(ActivityReportService.cell("+46 70")).isEqualTo("\"'+46 70\"");
        assertThat(ActivityReportService.cell(null)).isEqualTo("\"\"");
    }
}
