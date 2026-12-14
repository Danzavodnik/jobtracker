package se.danzavodnik.jobtracker.savedsearch;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.danzavodnik.jobtracker.platsbanken.PlatsbankenClient;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenSearchResponse;
import se.danzavodnik.jobtracker.platsbanken.search.InvalidSearchCriteriaException;
import se.danzavodnik.jobtracker.platsbanken.search.JobSearchCriteria;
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
    private final int maxSavedSearchesPerUser;

    public SavedSearchService(SavedSearchRepository savedSearchRepository,
                              SavedSearchHitRepository hitRepository,
                              PlatsbankenClient platsbankenClient,
                              Clock clock,
                              @Value("${jobtracker.saved-search.max-per-user:10}") int maxSavedSearchesPerUser) {
        this.savedSearchRepository = savedSearchRepository;
        this.hitRepository = hitRepository;
        this.platsbankenClient = platsbankenClient;
        this.clock = clock;
        this.maxSavedSearchesPerUser = maxSavedSearchesPerUser;
    }

    // ---------- CRUD ----------

    @Transactional(readOnly = true)
    public List<SavedSearchResponse> findAll(Long ownerId) {
        Map<Long, Long> unseenCounts = hitRepository.countUnseenPerSavedSearch(ownerId).stream()
                .collect(Collectors.toMap(UnseenCount::savedSearchId, UnseenCount::count));

        return savedSearchRepository.findByOwnerIdOrderByCreatedAtDesc(ownerId).stream()
                .map(search -> SavedSearchResponse.from(search, unseenCounts.getOrDefault(search.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public SavedSearch findById(Long ownerId, Long id) {
        return savedSearchRepository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new SavedSearchNotFoundException(id));
    }

    public SavedSearch create(Long ownerId, CreateSavedSearchRequest request) {
        // Taket skyddar både vår app och Platsbanken mot att en användare skapar tusentals sökningar
        if (savedSearchRepository.countByOwnerId(ownerId) >= maxSavedSearchesPerUser) {
            throw new SavedSearchLimitReachedException(maxSavedSearchesPerUser);
        }
        JobSearchCriteria criteria = request.toCriteria();
        if (!criteria.hasAnyCondition()) {
            // Utan villkor skulle bevakningen bara visa "alla nya annonser i hela Sverige"
            throw new InvalidSearchCriteriaException("A saved search needs a search text or at least one filter");
        }
        return savedSearchRepository.save(new SavedSearch(ownerId, request.name().trim(), criteria));
    }

    @Transactional
    public void delete(Long ownerId, Long id) {
        SavedSearch savedSearch = findById(ownerId, id);
        savedSearchRepository.delete(savedSearch);   // träffarna tas bort av ON DELETE CASCADE i databasen
    }

    // ---------- träffar ----------

    @Transactional(readOnly = true)
    public List<SavedSearchHitResponse> findHits(Long ownerId, Long savedSearchId, boolean onlyUnseen) {
        ensureOwned(ownerId, savedSearchId);
        List<SavedSearchHit> hits = onlyUnseen
                ? hitRepository.findBySavedSearchIdAndSeenFalseOrderByFoundAtDesc(savedSearchId)
                : hitRepository.findBySavedSearchIdOrderByFoundAtDesc(savedSearchId);
        return hits.stream().map(SavedSearchHitResponse::from).toList();
    }

    @Transactional
    public int markAllSeen(Long ownerId, Long savedSearchId) {
        ensureOwned(ownerId, savedSearchId);
        return hitRepository.markAllSeen(savedSearchId);
    }

    // ---------- körning ----------

    public RunResult run(Long ownerId, Long savedSearchId) {
        return run(findById(ownerId, savedSearchId));
    }

    /**
     * Kör sökningen mot Platsbanken och sparar annonser som sökningen inte har sett tidigare.
     * Ingen @Transactional här: HTTP-anropet görs först, sedan sparas allt i korta transaktioner.
     * Används även av schemaläggaren, som kör alla användares sökningar.
     */
    public RunResult run(SavedSearch savedSearch) {
        PlatsbankenSearchResponse response =
                platsbankenClient.search(savedSearch.toCriteria(), MAX_RESULTS_PER_RUN, 0);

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

    private void ensureOwned(Long ownerId, Long savedSearchId) {
        if (!savedSearchRepository.existsByIdAndOwnerId(savedSearchId, ownerId)) {
            throw new SavedSearchNotFoundException(savedSearchId);
        }
    }
}
