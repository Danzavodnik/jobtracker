package se.danzavodnik.jobtracker.savedsearch;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import se.danzavodnik.jobtracker.auth.CurrentUser;
import se.danzavodnik.jobtracker.savedsearch.dto.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/saved-searches")
public class SavedSearchController {

    private final SavedSearchService service;

    public SavedSearchController(SavedSearchService service) {
        this.service = service;
    }

    @GetMapping
    public List<SavedSearchResponse> getAll(@AuthenticationPrincipal Jwt jwt) {
        return service.findAll(CurrentUser.id(jwt));
    }

    @PostMapping
    public ResponseEntity<SavedSearchResponse> create(@AuthenticationPrincipal Jwt jwt,
                                                      @Valid @RequestBody CreateSavedSearchRequest request) {
        SavedSearch created = service.create(CurrentUser.id(jwt), request);

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.getId())
                .toUri();

        return ResponseEntity.created(location).body(SavedSearchResponse.from(created, 0));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        service.delete(CurrentUser.id(jwt), id);
        return ResponseEntity.noContent().build();
    }

    /** Kör sökningen direkt, utan att vänta på schemat. */
    @PostMapping("/{id}/run")
    public RunResult run(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.run(CurrentUser.id(jwt), id);
    }

    @GetMapping("/{id}/hits")
    public List<SavedSearchHitResponse> getHits(@AuthenticationPrincipal Jwt jwt,
                                                @PathVariable Long id,
                                                @RequestParam(defaultValue = "false") boolean onlyUnseen) {
        return service.findHits(CurrentUser.id(jwt), id, onlyUnseen);
    }

    @PostMapping("/{id}/hits/mark-seen")
    public ResponseEntity<Void> markAllSeen(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        service.markAllSeen(CurrentUser.id(jwt), id);
        return ResponseEntity.noContent().build();
    }
}
