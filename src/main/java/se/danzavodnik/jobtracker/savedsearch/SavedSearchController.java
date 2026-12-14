package se.danzavodnik.jobtracker.savedsearch;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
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
    public List<SavedSearchResponse> getAll() {
        return service.findAll();
    }

    @PostMapping
    public ResponseEntity<SavedSearchResponse> create(@Valid @RequestBody CreateSavedSearchRequest request) {
        SavedSearch created = service.create(request);

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.getId())
                .toUri();

        return ResponseEntity.created(location).body(SavedSearchResponse.from(created, 0));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    /** Kör sökningen direkt, utan att vänta på schemat. */
    @PostMapping("/{id}/run")
    public RunResult run(@PathVariable Long id) {
        return service.run(id);
    }

    @GetMapping("/{id}/hits")
    public List<SavedSearchHitResponse> getHits(@PathVariable Long id,
                                                @RequestParam(defaultValue = "false") boolean onlyUnseen) {
        return service.findHits(id, onlyUnseen);
    }

    @PostMapping("/{id}/hits/mark-seen")
    public ResponseEntity<Void> markAllSeen(@PathVariable Long id) {
        service.markAllSeen(id);
        return ResponseEntity.noContent().build();
    }
}
