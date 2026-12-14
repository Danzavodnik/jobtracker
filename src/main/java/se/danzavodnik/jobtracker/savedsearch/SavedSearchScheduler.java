package se.danzavodnik.jobtracker.savedsearch;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import se.danzavodnik.jobtracker.savedsearch.dto.RunResult;

import java.util.List;

/**
 * Kör alla sparade sökningar automatiskt enligt cron-uttrycket i application.properties.
 */
@Component
public class SavedSearchScheduler {

    private static final Logger log = LoggerFactory.getLogger(SavedSearchScheduler.class);

    private final SavedSearchRepository savedSearchRepository;
    private final SavedSearchService savedSearchService;

    public SavedSearchScheduler(SavedSearchRepository savedSearchRepository,
                                SavedSearchService savedSearchService) {
        this.savedSearchRepository = savedSearchRepository;
        this.savedSearchService = savedSearchService;
    }

    @Scheduled(cron = "${jobtracker.watch.cron}", zone = "Europe/Stockholm")
    public void runAllSavedSearches() {
        List<SavedSearch> savedSearches = savedSearchRepository.findAll();
        log.info("Running {} saved searches", savedSearches.size());

        int totalNewHits = 0;
        int failed = 0;

        for (SavedSearch savedSearch : savedSearches) {
            try {
                RunResult result = savedSearchService.run(savedSearch);
                totalNewHits += result.newHits();
                log.info("Saved search '{}' (id {}) found {} new ads",
                        savedSearch.getName(), savedSearch.getId(), result.newHits());
            } catch (RuntimeException e) {
                // En misslyckad sökning ska inte stoppa resten
                failed++;
                log.warn("Saved search '{}' (id {}) failed: {}",
                        savedSearch.getName(), savedSearch.getId(), e.getMessage());
            }
        }

        log.info("Saved searches done: {} new ads, {} failed", totalNewHits, failed);
    }
}
