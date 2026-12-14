package se.danzavodnik.jobtracker.report;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import se.danzavodnik.jobtracker.auth.CurrentUser;
import se.danzavodnik.jobtracker.report.dto.ActivityReport;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/reports/activity")
public class ActivityReportController {

    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final ActivityReportService service;

    public ActivityReportController(ActivityReportService service) {
        this.service = service;
    }

    /** ?month=2026-12, utelämnad = innevarande månad. */
    @GetMapping
    public ActivityReport report(@AuthenticationPrincipal Jwt jwt,
                                 @RequestParam(required = false) String month) {
        return service.report(CurrentUser.id(jwt), month);
    }

    @GetMapping("/csv")
    public ResponseEntity<String> reportAsCsv(@AuthenticationPrincipal Jwt jwt,
                                              @RequestParam(required = false) String month) {
        ActivityReportService.CsvReport csv = service.reportAsCsv(CurrentUser.id(jwt), month);

        return ResponseEntity.ok()
                .contentType(CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("sokta-jobb-" + csv.month() + ".csv")
                        .build()
                        .toString())
                .body(csv.content());
    }
}
