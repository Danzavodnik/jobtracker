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
import se.danzavodnik.jobtracker.TestcontainersConfiguration;
import se.danzavodnik.jobtracker.platsbanken.PlatsbankenClient;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenSearchResponse;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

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

    @MockitoBean
    private PlatsbankenClient platsbankenClient;

    @BeforeEach
    void cleanDatabase() {
        savedSearchRepository.deleteAll();   // träffarna försvinner via ON DELETE CASCADE
    }

    private PlatsbankenAd ad(String id) {
        return new PlatsbankenAd(id, "Annons " + id, new PlatsbankenAd.Employer("Acme AB"),
                new PlatsbankenAd.WorkplaceAddress("Stockholm", "Stockholm", "Stockholms län"),
                null, "https://arbetsformedlingen.se/platsbanken/annonser/" + id, null, false);
    }

    private void platsbankenReturns(String query, PlatsbankenAd... ads) {
        when(platsbankenClient.search(eq(query), anyInt(), anyInt()))
                .thenReturn(new PlatsbankenSearchResponse(new PlatsbankenSearchResponse.Total(ads.length), List.of(ads)));
    }

    @Test
    void secondRun_onlySavesAdsThatAreNew() throws Exception {
        SavedSearch search = savedSearchRepository.save(new SavedSearch("Java", "java"));

        platsbankenReturns("java", ad("111"), ad("222"));
        mockMvc.perform(post("/api/saved-searches/" + search.getId() + "/run"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newHits").value(2));

        // Nästa dag har en ny annons dykt upp
        platsbankenReturns("java", ad("111"), ad("222"), ad("333"));
        mockMvc.perform(post("/api/saved-searches/" + search.getId() + "/run"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newHits").value(1));

        assertThat(hitRepository.findAdIdsBySavedSearchId(search.getId()))
                .containsExactlyInAnyOrder("111", "222", "333");
        assertThat(savedSearchRepository.findById(search.getId()).orElseThrow().getLastRunAt()).isNotNull();
    }

    @Test
    void unseenCount_andMarkSeen_workTogether() throws Exception {
        SavedSearch search = savedSearchRepository.save(new SavedSearch("Java", "java"));
        platsbankenReturns("java", ad("111"), ad("222"));
        savedSearchService.run(search.getId());

        mockMvc.perform(get("/api/saved-searches"))
                .andExpect(jsonPath("$[0].unseenHits").value(2));

        mockMvc.perform(post("/api/saved-searches/" + search.getId() + "/hits/mark-seen"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/saved-searches"))
                .andExpect(jsonPath("$[0].unseenHits").value(0));
        mockMvc.perform(get("/api/saved-searches/" + search.getId() + "/hits").param("onlyUnseen", "true"))
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/saved-searches/" + search.getId() + "/hits"))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void scheduler_runsAllSavedSearches() {
        SavedSearch java = savedSearchRepository.save(new SavedSearch("Java", "java"));
        SavedSearch python = savedSearchRepository.save(new SavedSearch("Python", "python"));
        platsbankenReturns("java", ad("111"));
        platsbankenReturns("python", ad("222"), ad("333"));

        scheduler.runAllSavedSearches();

        assertThat(hitRepository.findAdIdsBySavedSearchId(java.getId())).containsExactly("111");
        assertThat(hitRepository.findAdIdsBySavedSearchId(python.getId())).containsExactlyInAnyOrder("222", "333");
    }

    @Test
    void sameAdInTwoSearches_isStoredOncePerSearch() {
        SavedSearch first = savedSearchRepository.save(new SavedSearch("Java", "java"));
        SavedSearch second = savedSearchRepository.save(new SavedSearch("Backend", "backend"));
        platsbankenReturns("java", ad("111"));
        platsbankenReturns("backend", ad("111"));

        savedSearchService.run(first.getId());
        savedSearchService.run(second.getId());

        assertThat(hitRepository.count()).isEqualTo(2);
    }

    @Test
    void uniqueConstraint_preventsSameAdTwiceInOneSearch() {
        SavedSearch search = savedSearchRepository.save(new SavedSearch("Java", "java"));
        hitRepository.save(SavedSearchHit.from(search, ad("111")));

        assertThatThrownBy(() -> hitRepository.save(SavedSearchHit.from(search, ad("111"))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletingSearch_alsoDeletesItsHits() throws Exception {
        SavedSearch search = savedSearchRepository.save(new SavedSearch("Java", "java"));
        platsbankenReturns("java", ad("111"), ad("222"));
        savedSearchService.run(search.getId());
        assertThat(hitRepository.count()).isEqualTo(2);

        mockMvc.perform(delete("/api/saved-searches/" + search.getId()))
                .andExpect(status().isNoContent());

        assertThat(hitRepository.count()).isZero();
    }

    @Test
    void create_viaApi_persistsSearch() throws Exception {
        mockMvc.perform(post("/api/saved-searches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Java i Stockholm", "query": "java stockholm"}
                                """))
                .andExpect(status().isCreated());

        assertThat(savedSearchRepository.findAll())
                .extracting(SavedSearch::getQuery)
                .containsExactly("java stockholm");
    }
}
