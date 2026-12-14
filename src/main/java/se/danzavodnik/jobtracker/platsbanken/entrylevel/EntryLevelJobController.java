package se.danzavodnik.jobtracker.platsbanken.entrylevel;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import se.danzavodnik.jobtracker.auth.CurrentUser;
import se.danzavodnik.jobtracker.platsbanken.entrylevel.dto.EntryLevelSearchResult;
import se.danzavodnik.jobtracker.platsbanken.entrylevel.dto.JobProfileResponse;

import java.util.Arrays;
import java.util.List;

/**
 * "Bredare sökning": jobb utanför de egna färdigheterna. Det här är endpointen som knappen
 * i ett framtida gränssnitt kommer att anropa.
 */
@RestController
@RequestMapping("/api/platsbanken/entry-level")
public class EntryLevelJobController {

    private final EntryLevelJobService service;

    public EntryLevelJobController(EntryLevelJobService service) {
        this.service = service;
    }

    @GetMapping
    public EntryLevelSearchResult search(@AuthenticationPrincipal Jwt jwt,
                                         @RequestParam(defaultValue = "ALL") JobProfile profile,
                                         @RequestParam(defaultValue = "20") @Min(1) @Max(50) int limit) {
        return service.search(CurrentUser.id(jwt), profile, limit);
    }

    @GetMapping("/profiles")
    public List<JobProfileResponse> profiles() {
        return Arrays.stream(JobProfile.values()).map(JobProfileResponse::from).toList();
    }
}
