package se.danzavodnik.jobtracker.platsbanken;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import se.danzavodnik.jobtracker.jobapplication.JobApplication;
import se.danzavodnik.jobtracker.jobapplication.dto.JobApplicationResponse;
import se.danzavodnik.jobtracker.platsbanken.dto.PlatsbankenSearchResult;

import java.net.URI;

@RestController
@RequestMapping("/api/platsbanken")
public class PlatsbankenController {

    private final PlatsbankenService service;

    public PlatsbankenController(PlatsbankenService service) {
        this.service = service;
    }

    @GetMapping("/search")
    public PlatsbankenSearchResult search(
            @RequestParam @NotBlank String q,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit,
            @RequestParam(defaultValue = "0") @Min(0) int offset) {
        return service.search(q, limit, offset);
    }

    @PostMapping("/ads/{adId}/import")
    public ResponseEntity<JobApplicationResponse> importAd(@PathVariable String adId) {
        JobApplication imported = service.importAd(adId);

        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/applications/{id}")
                .buildAndExpand(imported.getId())
                .toUri();

        return ResponseEntity.created(location).body(JobApplicationResponse.from(imported));
    }
}
