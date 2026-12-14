package se.danzavodnik.jobtracker.jobapplication;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import se.danzavodnik.jobtracker.auth.CurrentUser;
import se.danzavodnik.jobtracker.jobapplication.dto.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/applications")
public class JobApplicationController {

    private final JobApplicationService service;

    public JobApplicationController(JobApplicationService service) {
        this.service = service;
    }

    @GetMapping
    public List<JobApplicationResponse> getAll(@AuthenticationPrincipal Jwt jwt,
                                               @RequestParam(required = false) ApplicationStatus status) {
        return service.findAll(CurrentUser.id(jwt), status).stream()
                .map(JobApplicationResponse::from)
                .toList();
    }

    @GetMapping("/{id}")
    public JobApplicationResponse getById(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return JobApplicationResponse.from(service.findById(CurrentUser.id(jwt), id));
    }

    @PostMapping
    public ResponseEntity<JobApplicationResponse> create(@AuthenticationPrincipal Jwt jwt,
                                                         @Valid @RequestBody CreateJobApplicationRequest request) {
        JobApplication created = service.create(CurrentUser.id(jwt), request);

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.getId())
                .toUri();

        return ResponseEntity.created(location).body(JobApplicationResponse.from(created));
    }

    @PutMapping("/{id}")
    public JobApplicationResponse update(@AuthenticationPrincipal Jwt jwt,
                                         @PathVariable Long id,
                                         @Valid @RequestBody UpdateJobApplicationRequest request) {
        return JobApplicationResponse.from(service.update(CurrentUser.id(jwt), id, request));
    }

    @PatchMapping("/{id}/status")
    public JobApplicationResponse updateStatus(@AuthenticationPrincipal Jwt jwt,
                                               @PathVariable Long id,
                                               @Valid @RequestBody UpdateStatusRequest request) {
        return JobApplicationResponse.from(service.updateStatus(CurrentUser.id(jwt), id, request.status()));
    }

    @PatchMapping("/{id}/applied-date")
    public JobApplicationResponse updateAppliedDate(@AuthenticationPrincipal Jwt jwt,
                                                    @PathVariable Long id,
                                                    @Valid @RequestBody UpdateAppliedDateRequest request) {
        return JobApplicationResponse.from(service.updateAppliedDate(CurrentUser.id(jwt), id, request.appliedAt()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        service.delete(CurrentUser.id(jwt), id);
        return ResponseEntity.noContent().build();
    }
}
