package se.danzavodnik.jobtracker.savedsearch;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.danzavodnik.jobtracker.platsbanken.PlatsbankenClient;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenSearchResponse;
import se.danzavodnik.jobtracker.savedsearch.dto.CreateSavedSearchRequest;
import se.danzavodnik.jobtracker.savedsearch.dto.RunResult;
import se.danzavodnik.jobtracker.savedsearch.dto.SavedSearchHitResponse;
import se.danzavodnik.jobtracker.savedsearch.dto.SavedSearchResponse;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class SavedSearchService {

    /** Hur många annonser vi hämtar per körning (Platsbankens API tillåter max 100 per anrop). */
    static final int MAX_RESULTS_PER_RUN = 100;

    private final SavedSearchRepository savedSearchRepository;
    private final SavedSearchHitRepository hitRepository;
    private final PlatsbankenClient platsbankenClient;
    private final Clock clock;

    public SavedSearchService(SavedSearchRepository savedSearchRepository,
                              SavedSearchHitRepository hitRepository,
                              PlatsbankenClient platsbankenClient,
                              Clock clock) {
        this.savedSearchRepository = savedSearchRepository;
        this.hitRepository = hitRepository;
        this.platsbankenClient = platsbankenClient;
        this.clock = clock;
    }

    // ---------- CRUD ----------

    @Transactional(readOnly = true)
    public List<SavedSearchResponse> findAll() {
        Map<Long, Long> unseenCounts = hitRepository.countUnseenPerSavedSearch().stream()
                .collect(Collectors.toMap(UnseenCount::savedSearchId, UnseenCount::count));

        return savedSearchRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(search -> SavedSearchResponse.from(search, unseenCounts.getOrDefault(search.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public SavedSearch findById(Long id) {
        return savedSearchRepository.findById(id)
                .orElseThrow(() -> new SavedSearchNotFoundException(id));
    }

    public SavedSearch create(CreateSavedSearchRequest request) {
        return savedSearchRepository.save(new SavedSearch(request.name().trim(), request.query().trim()));
    }

    @Transactional
    public void delete(Long id) {
        SavedSearch savedSearch = findById(id);
        savedSearchRepository.delete(savedSearch);   // träffarna tas bort av ON DELETE CASCADE i databasen
    }

    // ---------- träffar ----------

    @Transactional(readOnly = true)
    public List<SavedSearchHitResponse> findHits(Long savedSearchId, boolean onlyUnseen) {
        ensureExists(savedSearchId);
        List<SavedSearchHit> hits = onlyUnseen
                ? hitRepository.findBySavedSearchIdAndSeenFalseOrderByFoundAtDesc(savedSearchId)
                : hitRepository.findBySavedSearchIdOrderByFoundAtDesc(savedSearchId);
        return hits.stream().map(SavedSearchHitResponse::from).toList();
    }

    @Transactional
    public int markAllSeen(Long savedSearchId) {
        ensureExists(savedSearchId);
        return hitRepository.markAllSeen(savedSearchId);
    }

    // ---------- körning ----------

    public RunResult run(Long savedSearchId) {
        return run(findById(savedSearchId));
    }

    /**
     * Kör sökningen mot Platsbanken och sparar annonser som sökningen inte har sett tidigare.
     * Ingen @Transactional här: HTTP-anropet görs först, sedan sparas allt i korta transaktioner.
     */
    public RunResult run(SavedSearch savedSearch) {
        PlatsbankenSearchResponse response =
                platsbankenClient.search(savedSearch.getQuery(), MAX_RESULTS_PER_RUN, 0);

        Set<String> knownAdIds = new HashSet<>(hitRepository.findAdIdsBySavedSearchId(savedSearch.getId()));

        List<SavedSearchHit> newHits = new ArrayList<>();
        for (PlatsbankenAd ad : response.hitsOrEmpty()) {
            // add() returnerar false om id:t redan fanns – då hoppar vi över annonsen.
            // Det skyddar även mot dubbletter inom samma svar.
            if (ad.id() != null && knownAdIds.add(ad.id())) {
                newHits.add(SavedSearchHit.from(savedSearch, ad));
            }
        }

        hitRepository.saveAll(newHits);
        savedSearch.markRun(Instant.now(clock));
        savedSearchRepository.save(savedSearch);

        return new RunResult(savedSearch.getId(), newHits.size());
    }

    private void ensureExists(Long savedSearchId) {
        if (!savedSearchRepository.existsById(savedSearchId)) {
            throw new SavedSearchNotFoundException(savedSearchId);
        }
    }
}
