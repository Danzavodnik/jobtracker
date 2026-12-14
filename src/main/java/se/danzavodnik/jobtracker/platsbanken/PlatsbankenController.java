package se.danzavodnik.jobtracker.platsbanken;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import se.danzavodnik.jobtracker.auth.CurrentUser;
import se.danzavodnik.jobtracker.jobapplication.JobApplication;
import se.danzavodnik.jobtracker.jobapplication.dto.JobApplicationResponse;
import se.danzavodnik.jobtracker.platsbanken.dto.PlatsbankenSearchResult;
import se.danzavodnik.jobtracker.platsbanken.search.JobSearchCriteria;
import se.danzavodnik.jobtracker.platsbanken.search.SortOrder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/platsbanken")
public class PlatsbankenController {

    private final PlatsbankenService service;

    public PlatsbankenController(PlatsbankenService service) {
        this.service = service;
    }

    /**
     * Sökning med samma filter som Platsbanken. Alla parametrar är valfria –
     * utan några alls visas de senast publicerade annonserna.
     * Listor anges som upprepade parametrar: ?municipality=A&municipality=B
     */
    @GetMapping("/search")
    public PlatsbankenSearchResult search(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) List<String> municipality,
            @RequestParam(required = false) List<String> region,
            @RequestParam(defaultValue = "false") boolean noDrivingLicense,
            @RequestParam(defaultValue = "false") boolean noExperience,
            @RequestParam(required = false) List<String> worktimeExtent,
            @RequestParam(required = false) List<String> employmentType,
            @RequestParam(defaultValue = "false") boolean remoteOnly,
            @RequestParam(defaultValue = "false") boolean traineeOnly,
            @RequestParam(required = false) Integer publishedWithinDays,
            @RequestParam(required = false) SortOrder sort,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit,
            @RequestParam(defaultValue = "0") @Min(0) @Max(2000) int offset) {
        JobSearchCriteria criteria = new JobSearchCriteria(q, municipality, region, noDrivingLicense, noExperience,
                worktimeExtent, employmentType, remoteOnly, traineeOnly, publishedWithinDays, sort);
        return service.search(CurrentUser.id(jwt), criteria, limit, offset);
    }

    @PostMapping("/ads/{adId}/import")
    public ResponseEntity<JobApplicationResponse> importAd(@AuthenticationPrincipal Jwt jwt,
                                                           @PathVariable String adId) {
        JobApplication imported = service.importAd(CurrentUser.id(jwt), adId);

        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/applications/{id}")
                .buildAndExpand(imported.getId())
                .toUri();

        return ResponseEntity.created(location).body(JobApplicationResponse.from(imported));
    }
}
