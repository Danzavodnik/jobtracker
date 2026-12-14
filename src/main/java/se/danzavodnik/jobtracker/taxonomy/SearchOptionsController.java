package se.danzavodnik.jobtracker.taxonomy;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import se.danzavodnik.jobtracker.taxonomy.dto.SearchOptions;

@RestController
public class SearchOptionsController {

    private final SearchOptionsService service;

    public SearchOptionsController(SearchOptionsService service) {
        this.service = service;
    }

    /** Län med kommuner, omfattningar och anställningsformer – valen i sökfiltren. */
    @GetMapping("/api/search-options")
    public SearchOptions searchOptions() {
        return service.getOptions();
    }
}
