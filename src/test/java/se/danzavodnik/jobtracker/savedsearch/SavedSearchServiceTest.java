package se.danzavodnik.jobtracker.savedsearch;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import se.danzavodnik.jobtracker.platsbanken.PlatsbankenClient;
import se.danzavodnik.jobtracker.platsbanken.PlatsbankenUnavailableException;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenSearchResponse;
import se.danzavodnik.jobtracker.savedsearch.dto.CreateSavedSearchRequest;
import se.danzavodnik.jobtracker.savedsearch.dto.RunResult;
import se.danzavodnik.jobtracker.savedsearch.dto.SavedSearchResponse;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SavedSearchServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-15T06:00:00Z");

    @Mock
    private SavedSearchRepository savedSearchRepository;

    @Mock
    private SavedSearchHitRepository hitRepository;

    @Mock
    private PlatsbankenClient platsbankenClient;

    private SavedSearchService service;

    @BeforeEach
    void setUp() {
        // En fast klocka gör att vi kan kontrollera exakt vilken tid som sparas
        Clock fixedClock = Clock.fixed(NOW, ZoneOffset.UTC);
        service = new SavedSearchService(savedSearchRepository, hitRepository, platsbankenClient, fixedClock);
    }

    private SavedSearch savedSearch(Long id, String query) {
        SavedSearch search = new SavedSearch("Java i Stockholm", query);
        ReflectionTestUtils.setField(search, "id", id);
        return search;
    }

    private PlatsbankenAd ad(String id) {
        return new PlatsbankenAd(id, "Annons " + id, new PlatsbankenAd.Employer("Acme AB"),
                null, null, "https://arbetsformedlingen.se/platsbanken/annonser/" + id, null, false);
    }

    private PlatsbankenSearchResponse response(PlatsbankenAd... ads) {
        return new PlatsbankenSearchResponse(new PlatsbankenSearchResponse.Total(ads.length), List.of(ads));
    }

    // ---------- run ----------

    @Test
    @SuppressWarnings("unchecked")
    void run_savesOnlyAdsThatHaveNotBeenSeenBefore() {
        SavedSearch search = savedSearch(1L, "java stockholm");
        when(platsbankenClient.search("java stockholm", SavedSearchService.MAX_RESULTS_PER_RUN, 0))
                .thenReturn(response(ad("111"), ad("222"), ad("333")));
        when(hitRepository.findAdIdsBySavedSearchId(1L)).thenReturn(List.of("111"));   // 111 hittades förra gången

        RunResult result = service.run(search);

        assertThat(result.newHits()).isEqualTo(2);

        // ArgumentCaptor fångar listan som skickades till saveAll, så att vi kan undersöka den
        ArgumentCaptor<List<SavedSearchHit>> captor = ArgumentCaptor.forClass(List.class);
        verify(hitRepository).saveAll(captor.capture());
        assertThat(captor.getValue())
                .extracting(SavedSearchHit::getAdId)
                .containsExactly("222", "333");
    }

    @Test
    void run_updatesLastRunAt_withTimeFromClock() {
        SavedSearch search = savedSearch(1L, "java");
        when(platsbankenClient.search(any(), anyInt(), anyInt())).thenReturn(response());
        when(hitRepository.findAdIdsBySavedSearchId(1L)).thenReturn(List.of());

        service.run(search);

        assertThat(search.getLastRunAt()).isEqualTo(NOW);
        verify(savedSearchRepository).save(search);
    }

    @Test
    @SuppressWarnings("unchecked")
    void run_ignoresDuplicateAdsWithinSameResponse() {
        SavedSearch search = savedSearch(1L, "java");
        when(platsbankenClient.search(any(), anyInt(), anyInt())).thenReturn(response(ad("111"), ad("111")));
        when(hitRepository.findAdIdsBySavedSearchId(1L)).thenReturn(List.of());

        RunResult result = service.run(search);

        assertThat(result.newHits()).isEqualTo(1);
        ArgumentCaptor<List<SavedSearchHit>> captor = ArgumentCaptor.forClass(List.class);
        verify(hitRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
    }

    @Test
    void run_doesNotUpdateLastRunAt_whenPlatsbankenFails() {
        SavedSearch search = savedSearch(1L, "java");
        when(platsbankenClient.search(any(), anyInt(), anyInt()))
                .thenThrow(new PlatsbankenUnavailableException("down", new RuntimeException()));

        assertThatThrownBy(() -> service.run(search))
                .isInstanceOf(PlatsbankenUnavailableException.class);

        assertThat(search.getLastRunAt()).isNull();
        verify(hitRepository, never()).saveAll(any());
        verify(savedSearchRepository, never()).save(any());
    }

    @Test
    void runById_throwsNotFound_forUnknownId() {
        when(savedSearchRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.run(99L))
                .isInstanceOf(SavedSearchNotFoundException.class);
        verifyNoInteractions(platsbankenClient);
    }

    // ---------- findAll ----------

    @Test
    void findAll_includesUnseenCountPerSearch_andZeroWhenNone() {
        when(hitRepository.countUnseenPerSavedSearch()).thenReturn(List.of(new UnseenCount(1L, 5L)));
        when(savedSearchRepository.findAllByOrderByCreatedAtDesc())
                .thenReturn(List.of(savedSearch(1L, "java"), savedSearch(2L, "python")));

        List<SavedSearchResponse> result = service.findAll();

        assertThat(result).extracting(SavedSearchResponse::unseenHits).containsExactly(5L, 0L);
    }

    // ---------- create / hits ----------

    @Test
    void create_trimsWhitespace() {
        when(savedSearchRepository.save(any(SavedSearch.class))).thenAnswer(inv -> inv.getArgument(0));

        SavedSearch created = service.create(new CreateSavedSearchRequest("  Java  ", "  java stockholm "));

        assertThat(created.getName()).isEqualTo("Java");
        assertThat(created.getQuery()).isEqualTo("java stockholm");
    }

    @Test
    void findHits_throwsNotFound_forUnknownSearch() {
        when(savedSearchRepository.existsById(99L)).thenReturn(false);

        assertThatThrownBy(() -> service.findHits(99L, false))
                .isInstanceOf(SavedSearchNotFoundException.class);
    }

    @Test
    void markAllSeen_delegatesToRepository() {
        when(savedSearchRepository.existsById(1L)).thenReturn(true);
        when(hitRepository.markAllSeen(1L)).thenReturn(3);

        assertThat(service.markAllSeen(1L)).isEqualTo(3);
    }
}
