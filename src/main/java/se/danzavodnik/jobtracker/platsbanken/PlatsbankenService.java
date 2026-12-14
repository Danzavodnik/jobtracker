package se.danzavodnik.jobtracker.platsbanken;

import org.springframework.stereotype.Service;
import se.danzavodnik.jobtracker.jobapplication.ApplicationSource;
import se.danzavodnik.jobtracker.jobapplication.JobApplication;
import se.danzavodnik.jobtracker.jobapplication.JobApplicationRepository;
import se.danzavodnik.jobtracker.matching.MatchResult;
import se.danzavodnik.jobtracker.matching.SkillMatcher;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenSearchResponse;
import se.danzavodnik.jobtracker.platsbanken.dto.PlatsbankenAdResponse;
import se.danzavodnik.jobtracker.platsbanken.dto.PlatsbankenSearchResult;
import se.danzavodnik.jobtracker.platsbanken.search.JobSearchCriteria;
import se.danzavodnik.jobtracker.platsbanken.search.SortOrder;
import se.danzavodnik.jobtracker.skill.SkillService;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Ingen @Transactional på klassen: HTTP-anrop till Platsbanken ska inte göras
 * medan en databastransaktion hålls öppen. Repository-metoderna har egna, korta transaktioner.
 */
@Service
public class PlatsbankenService {

    static final String UNKNOWN_EMPLOYER = "Unknown employer";
    private static final int MAX_TEXT_LENGTH = 200;

    private final PlatsbankenClient client;
    private final JobApplicationRepository repository;
    private final SkillService skillService;
    private final SkillMatcher skillMatcher;

    public PlatsbankenService(PlatsbankenClient client,
                              JobApplicationRepository repository,
                              SkillService skillService,
                              SkillMatcher skillMatcher) {
        this.client = client;
        this.repository = repository;
        this.skillService = skillService;
        this.skillMatcher = skillMatcher;
    }

    public PlatsbankenSearchResult search(Long ownerId, JobSearchCriteria criteria, int limit, int offset) {
        PlatsbankenSearchResponse response = client.search(criteria, limit, offset);
        List<PlatsbankenAd> hits = response.hitsOrEmpty();

        // En enda databasfråga för alla annonser i stället för en per annons (bara den här användarens)
        List<String> adIds = hits.stream().map(PlatsbankenAd::id).toList();
        Set<String> importedIds = repository.findByOwnerIdAndExternalIdIn(ownerId, adIds).stream()
                .map(JobApplication::getExternalId)
                .collect(Collectors.toSet());

        // Matchning mot användarens färdigheter (om hen har angett några)
        List<String> skills = skillService.getSkills(ownerId);
        List<PlatsbankenAdResponse> ads = hits.stream()
                .map(ad -> {
                    MatchResult match = skills.isEmpty() ? null : skillMatcher.match(skills, ad);
                    return PlatsbankenAdResponse.from(ad, importedIds.contains(ad.id()), match);
                })
                .toList();

        // Sortering på matchning görs här, eftersom Platsbanken inte känner till användarens färdigheter.
        // Den gäller bara annonserna på den aktuella sidan.
        if (criteria.sort() == SortOrder.MATCH && !skills.isEmpty()) {
            ads = ads.stream()
                    .sorted(Comparator.comparing(PlatsbankenAdResponse::matchScore).reversed())
                    .toList();
        }

        return new PlatsbankenSearchResult(response.totalCount(), ads);
    }

    public JobApplication importAd(Long ownerId, String adId) {
        if (repository.existsByOwnerIdAndExternalId(ownerId, adId)) {
            throw new AdAlreadyImportedException(adId);
        }

        PlatsbankenAd ad = client.findAd(adId)
                .orElseThrow(() -> new PlatsbankenAdNotFoundException(adId));

        String company = ad.employerName() != null ? ad.employerName() : UNKNOWN_EMPLOYER;
        JobApplication application = new JobApplication(
                ownerId, truncate(ad.headline()), truncate(company), ApplicationSource.PLATSBANKEN);
        application.setExternalId(ad.id());
        application.setLocation(truncate(ad.location()));
        application.setUrl(ad.webpageUrl());
        if (ad.applicationDeadline() != null) {
            application.setDeadline(ad.applicationDeadline().toLocalDate());
        }

        return repository.save(application);
    }

    private static String truncate(String text) {
        if (text == null || text.length() <= MAX_TEXT_LENGTH) {
            return text;
        }
        return text.substring(0, MAX_TEXT_LENGTH);
    }
}
