package se.danzavodnik.jobtracker.savedsearch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.danzavodnik.jobtracker.platsbanken.PlatsbankenUnavailableException;
import se.danzavodnik.jobtracker.savedsearch.dto.RunResult;

import java.util.List;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SavedSearchSchedulerTest {

    @Mock
    private SavedSearchRepository savedSearchRepository;

    @Mock
    private SavedSearchService savedSearchService;

    @InjectMocks
    private SavedSearchScheduler scheduler;

    @Test
    void oneFailingSearch_doesNotStopTheOthers() {
        SavedSearch failing = new SavedSearch(1L, "Trasig", "java");
        SavedSearch working = new SavedSearch(2L, "Fungerar", "python");
        when(savedSearchRepository.findAll()).thenReturn(List.of(failing, working));
        when(savedSearchService.run(failing))
                .thenThrow(new PlatsbankenUnavailableException("down", new RuntimeException()));
        when(savedSearchService.run(working)).thenReturn(new RunResult(2L, 4));

        scheduler.runAllSavedSearches();   // ska inte kasta något exception

        verify(savedSearchService).run(failing);
        verify(savedSearchService).run(working);
    }

    @Test
    void noSavedSearches_doesNothing() {
        when(savedSearchRepository.findAll()).thenReturn(List.of());

        scheduler.runAllSavedSearches();

        verifyNoInteractions(savedSearchService);
    }
}
