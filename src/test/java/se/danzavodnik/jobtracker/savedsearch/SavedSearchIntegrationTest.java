package se.danzavodnik.jobtracker.savedsearch;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import se.danzavodnik.jobtracker.TestAuth;
import se.danzavodnik.jobtracker.TestcontainersConfiguration;
import se.danzavodnik.jobtracker.platsbanken.PlatsbankenClient;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenSearchResponse;
import se.danzavodnik.jobtracker.user.AppUserRepository;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static se.danzavodnik.jobtracker.TestAuth.asUser;

/**
 * Bevakningen mot en riktig PostgreSQL. Bara Platsbanken-klienten är mockad.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SavedSearchIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SavedSearchRepository savedSearchRepository;

    @Autowired
    private SavedSearchHitRepository hitRepository;

    @Autowired
    private SavedSearchService savedSearchService;

    @Autowired
    private SavedSearchScheduler scheduler;

    @Autowired
    private AppUserRepository userRepository;

    @MockitoBean
    private PlatsbankenClient platsbankenClient;

    private Long anna;
    private Long bertil;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();   // sökningar och träffar försvinner via ON DELETE CASCADE
        anna = TestAuth.createUser(userRepository, "anna@example.com").getId();
        bertil = TestAuth.createUser(userRepository, "bertil@example.com").getId();
    }

    private PlatsbankenAd ad(String id) {
        return new PlatsbankenAd(id, "Annons " + id, new PlatsbankenAd.Employer("Acme AB"),
                new PlatsbankenAd.WorkplaceAddress("Stockholm", "Stockholm", "Stockholms län"),
                null, "https://arbetsformedlingen.se/platsbanken/annonser/" + id, null, false);
    }

    private void platsbankenReturns(String query, PlatsbankenAd... ads) {
        when(platsbankenClient.search(argThat(c -> c != null && query.equals(c.query())), anyInt(), anyInt()))
                .thenReturn(new PlatsbankenSearchResponse(new PlatsbankenSearchResponse.Total(ads.length), List.of(ads)));
    }

    @Test
    void secondRun_onlySavesAdsThatAreNew() throws Exception {
        SavedSearch search = savedSearchRepository.save(new SavedSearch(anna, "Java", "java"));

        platsbankenReturns("java", ad("111"), ad("222"));
        mockMvc.perform(post("/api/saved-searches/" + search.getId() + "/run").with(asUser(anna)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newHits").value(2));

        // Nästa dag har en ny annons dykt upp
        platsbankenReturns("java", ad("111"), ad("222"), ad("333"));
        mockMvc.perform(post("/api/saved-searches/" + search.getId() + "/run").with(asUser(anna)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newHits").value(1));

        assertThat(hitRepository.findAdIdsBySavedSearchId(search.getId()))
                .containsExactlyInAnyOrder("111", "222", "333");
        assertThat(savedSearchRepository.findById(search.getId()).orElseThrow().getLastRunAt()).isNotNull();
    }

    @Test
    void unseenCount_andMarkSeen_workTogether() throws Exception {
        SavedSearch search = savedSearchRepository.save(new SavedSearch(anna, "Java", "java"));
        platsbankenReturns("java", ad("111"), ad("222"));
        savedSearchService.run(anna, search.getId());

        mockMvc.perform(get("/api/saved-searches").with(asUser(anna)))
                .andExpect(jsonPath("$[0].unseenHits").value(2));

        mockMvc.perform(post("/api/saved-searches/" + search.getId() + "/hits/mark-seen").with(asUser(anna)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/saved-searches").with(asUser(anna)))
                .andExpect(jsonPath("$[0].unseenHits").value(0));
        mockMvc.perform(get("/api/saved-searches/" + search.getId() + "/hits").param("onlyUnseen", "true").with(asUser(anna)))
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/saved-searches/" + search.getId() + "/hits").with(asUser(anna)))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void scheduler_runsEveryUsersSavedSearches() {
        SavedSearch annasSearch = savedSearchRepository.save(new SavedSearch(anna, "Java", "java"));
        SavedSearch bertilsSearch = savedSearchRepository.save(new SavedSearch(bertil, "Python", "python"));
        platsbankenReturns("java", ad("111"));
        platsbankenReturns("python", ad("222"), ad("333"));

        scheduler.runAllSavedSearches();

        assertThat(hitRepository.findAdIdsBySavedSearchId(annasSearch.getId())).containsExactly("111");
        assertThat(hitRepository.findAdIdsBySavedSearchId(bertilsSearch.getId())).containsExactlyInAnyOrder("222", "333");
    }

    @Test
    void usersOnlySeeTheirOwnSavedSearches() throws Exception {
        SavedSearch annasSearch = savedSearchRepository.save(new SavedSearch(anna, "Java", "java"));

        mockMvc.perform(get("/api/saved-searches").with(asUser(bertil)))
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(post("/api/saved-searches/" + annasSearch.getId() + "/run").with(asUser(bertil)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/saved-searches/" + annasSearch.getId() + "/hits").with(asUser(bertil)))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/saved-searches/" + annasSearch.getId()).with(asUser(bertil)))
                .andExpect(status().isNotFound());

        assertThat(savedSearchRepository.existsById(annasSearch.getId())).isTrue();
    }

    @Test
    void creatingMoreThanTheLimit_returns409() throws Exception {
        for (int i = 0; i < 10; i++) {
            savedSearchRepository.save(new SavedSearch(anna, "Sökning " + i, "java " + i));
        }

        mockMvc.perform(post("/api/saved-searches").with(asUser(anna))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "En för mycket", "query": "java"}
                                """))
                .andExpect(status().isConflict());

        // Taket gäller per användare – Bertil kan fortfarande skapa sökningar
        mockMvc.perform(post("/api/saved-searches").with(asUser(bertil))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Bertils första", "query": "java"}
                                """))
                .andExpect(status().isCreated());
    }

    @Test
    void uniqueConstraint_preventsSameAdTwiceInOneSearch() {
        SavedSearch search = savedSearchRepository.save(new SavedSearch(anna, "Java", "java"));
        hitRepository.save(SavedSearchHit.from(search, ad("111")));

        assertThatThrownBy(() -> hitRepository.save(SavedSearchHit.from(search, ad("111"))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletingSearch_alsoDeletesItsHits() throws Exception {
        SavedSearch search = savedSearchRepository.save(new SavedSearch(anna, "Java", "java"));
        platsbankenReturns("java", ad("111"), ad("222"));
        savedSearchService.run(anna, search.getId());
        assertThat(hitRepository.count()).isEqualTo(2);

        mockMvc.perform(delete("/api/saved-searches/" + search.getId()).with(asUser(anna)))
                .andExpect(status().isNoContent());

        assertThat(hitRepository.count()).isZero();
    }

    // ---------- filter ----------

    @Test
    void create_withFiltersOnly_savesThem_andRunUsesThem() throws Exception {
        mockMvc.perform(post("/api/saved-searches").with(asUser(anna))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Uppsala utan körkort", "regions": ["zBon_eET_fFU"],
                                 "municipalities": ["otaF_bQY_4ZD"], "noDrivingLicense": true,
                                 "worktimeExtents": ["6YE1_gAC_R2G"]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.query").doesNotExist())
                .andExpect(jsonPath("$.regions[0]").value("zBon_eET_fFU"))
                .andExpect(jsonPath("$.noDrivingLicense").value(true))
                .andExpect(jsonPath("$.noExperience").value(false));

        SavedSearch saved = savedSearchRepository.findByOwnerIdOrderByCreatedAtDesc(anna).get(0);
        assertThat(saved.getMunicipalities()).containsExactly("otaF_bQY_4ZD");
        assertThat(saved.getWorktimeExtents()).containsExactly("6YE1_gAC_R2G");

        when(platsbankenClient.search(argThat(c -> c != null && c.regions().equals(List.of("zBon_eET_fFU"))
                        && c.noDrivingLicense() && c.query() == null), anyInt(), anyInt()))
                .thenReturn(new PlatsbankenSearchResponse(new PlatsbankenSearchResponse.Total(1), List.of(ad("555"))));

        assertThat(savedSearchService.run(saved).newHits()).isEqualTo(1);
    }

    @Test
    void create_withoutTextOrFilters_returns400() throws Exception {
        mockMvc.perform(post("/api/saved-searches").with(asUser(anna))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Allt"}
                                """))
                .andExpect(status().isBadRequest());

        assertThat(savedSearchRepository.countByOwnerId(anna)).isZero();
    }

    @Test
    void hits_includeThePublicationDate() {
        SavedSearch search = savedSearchRepository.save(new SavedSearch(anna, "Java", "java"));
        PlatsbankenAd published = new PlatsbankenAd("777", "Annons", new PlatsbankenAd.Employer("Acme AB"),
                null, null, null, LocalDateTime.of(2026, 12, 14, 8, 15), false);
        platsbankenReturns("java", published);

        savedSearchService.run(search);

        assertThat(savedSearchService.findHits(anna, search.getId(), false).get(0).published())
                .isEqualTo(LocalDateTime.of(2026, 12, 14, 8, 15));
    }
}
