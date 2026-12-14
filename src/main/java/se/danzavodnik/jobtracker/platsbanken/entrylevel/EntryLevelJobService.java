package se.danzavodnik.jobtracker.platsbanken.entrylevel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import se.danzavodnik.jobtracker.jobapplication.JobApplication;
import se.danzavodnik.jobtracker.jobapplication.JobApplicationRepository;
import se.danzavodnik.jobtracker.platsbanken.PlatsbankenClient;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenSearchResponse;
import se.danzavodnik.jobtracker.platsbanken.entrylevel.dto.EntryLevelAdResponse;
import se.danzavodnik.jobtracker.platsbanken.entrylevel.dto.EntryLevelSearchResult;
import se.danzavodnik.jobtracker.platsbanken.search.JobSearchCriteria;
import se.danzavodnik.jobtracker.platsbanken.search.SortOrder;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Hämtar Platsbankens flöde och skickar varje annons genom EntryLevelFilter.
 *
 * Eftersom vårt eget filter tar bort en del annonser kan en sida på 100 ge färre träffar än önskat.
 * Därför hämtas fler sidor vid behov – men aldrig fler än MAX_PAGES, för att inte belasta Platsbanken.
 */
@Service
public class EntryLevelJobService {

    private static final Logger log = LoggerFactory.getLogger(EntryLevelJobService.class);

    static final int PAGE_SIZE = 100;
    static final int MAX_PAGES = 3;

    private final PlatsbankenClient client;
    private final EntryLevelFilter filter;
    private final JobApplicationRepository applicationRepository;

    public EntryLevelJobService(PlatsbankenClient client,
                                EntryLevelFilter filter,
                                JobApplicationRepository applicationRepository) {
        this.client = client;
        this.filter = filter;
        this.applicationRepository = applicationRepository;
    }

    public EntryLevelSearchResult search(Long ownerId, JobProfile profile, int limit) {
        return search(ownerId, profile, List.of(), List.of(), limit);
    }

    /**
     * @param municipalities kommun-id:n att begränsa till (tom lista = hela Sverige)
     * @param regions        läns-id:n att begränsa till (tom lista = hela Sverige)
     */
    public EntryLevelSearchResult search(Long ownerId, JobProfile profile,
                                         List<String> municipalities, List<String> regions, int limit) {
        // Platsbanken filtrerar själv bort annonser som kräver körkort eller erfarenhet.
        // Nyast först, som ett flöde.
        JobSearchCriteria criteria = new JobSearchCriteria(profile.query(), municipalities, regions,
                true, true, null, null, false, profile.traineeOnly(), null, SortOrder.NEWEST);

        List<PlatsbankenAd> accepted = new ArrayList<>();
        Map<String, List<AdWarning>> warningsByAdId = new HashMap<>();
        Map<ExclusionReason, Integer> excluded = new EnumMap<>(ExclusionReason.class);
        Set<String> seenIds = new HashSet<>();
        int scanned = 0;

        pages:
        for (int page = 0; page < MAX_PAGES; page++) {
            PlatsbankenSearchResponse response = client.search(criteria, PAGE_SIZE, page * PAGE_SIZE);
            List<PlatsbankenAd> hits = response.hitsOrEmpty();

            for (PlatsbankenAd ad : hits) {
                if (ad.id() == null || !seenIds.add(ad.id())) {
                    continue;   // samma annons kan dyka upp på två sidor om nya publiceras under tiden
                }
                scanned++;

                FilterDecision decision = filter.evaluate(ad);
                if (!decision.isIncluded()) {
                    excluded.merge(decision.exclusion(), 1, Integer::sum);
                    log.debug("Excluded ad {} ({}): {}", ad.id(), ad.headline(), decision.exclusion());
                    continue;
                }

                accepted.add(ad);
                warningsByAdId.put(ad.id(), decision.warnings());
                if (accepted.size() >= limit) {
                    break pages;
                }
            }

            if (hits.size() < PAGE_SIZE) {
                break;   // sista sidan
            }
        }

        Set<String> importedIds = applicationRepository
                .findByOwnerIdAndExternalIdIn(ownerId, accepted.stream().map(PlatsbankenAd::id).toList())
                .stream()
                .map(JobApplication::getExternalId)
                .collect(Collectors.toSet());

        List<EntryLevelAdResponse> ads = accepted.stream()
                .map(ad -> EntryLevelAdResponse.from(ad, warningsByAdId.get(ad.id()), importedIds.contains(ad.id())))
                .toList();

        log.info("Entry-level search '{}': scanned {}, returned {}, excluded {}",
                profile, scanned, ads.size(), excluded);
        return new EntryLevelSearchResult(profile, ads, scanned, excluded);
    }
}
