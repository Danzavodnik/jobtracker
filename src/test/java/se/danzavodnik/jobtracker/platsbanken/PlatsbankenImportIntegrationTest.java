package se.danzavodnik.jobtracker.platsbanken;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import se.danzavodnik.jobtracker.TestcontainersConfiguration;
import se.danzavodnik.jobtracker.jobapplication.ApplicationSource;
import se.danzavodnik.jobtracker.jobapplication.JobApplication;
import se.danzavodnik.jobtracker.jobapplication.JobApplicationRepository;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Hela importflödet mot en riktig PostgreSQL.
 * Bara PlatsbankenClient är mockad – tester ska aldrig bero på ett externt API som kan vara nere eller ändras.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PlatsbankenImportIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JobApplicationRepository repository;

    @MockitoBean
    private PlatsbankenClient client;

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
    }

    private PlatsbankenAd ad(String id) {
        return new PlatsbankenAd(
                id,
                "Javautvecklare",
                new PlatsbankenAd.Employer("Acme AB"),
                new PlatsbankenAd.WorkplaceAddress("Malmö", "Malmö", "Skåne län"),
                LocalDateTime.of(2026, 12, 31, 23, 59, 59),
                "https://arbetsformedlingen.se/platsbanken/annonser/" + id,
                LocalDateTime.of(2026, 12, 1, 10, 0),
                false);
    }

    @Test
    void import_savesApplicationWithPlatsbankenSourceInDatabase() throws Exception {
        when(client.findAd("111")).thenReturn(Optional.of(ad("111")));

        mockMvc.perform(post("/api/platsbanken/ads/111/import"))
                .andExpect(status().isCreated());

        List<JobApplication> saved = repository.findAll();
        assertThat(saved).hasSize(1);
        JobApplication application = saved.get(0);
        assertThat(application.getSource()).isEqualTo(ApplicationSource.PLATSBANKEN);
        assertThat(application.getExternalId()).isEqualTo("111");
        assertThat(application.getLocation()).isEqualTo("Malmö");
        assertThat(application.getDeadline()).isEqualTo(LocalDate.of(2026, 12, 31));
    }

    @Test
    void importingSameAdTwice_returns409_andKeepsOneRow() throws Exception {
        when(client.findAd("111")).thenReturn(Optional.of(ad("111")));

        mockMvc.perform(post("/api/platsbanken/ads/111/import"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/platsbanken/ads/111/import"))
                .andExpect(status().isConflict());

        assertThat(repository.findAll()).hasSize(1);
        verify(client, times(1)).findAd("111");   // andra försöket stoppades innan HTTP-anropet
    }

    @Test
    void importedAd_showsUpInApplicationList() throws Exception {
        when(client.findAd("111")).thenReturn(Optional.of(ad("111")));

        mockMvc.perform(post("/api/platsbanken/ads/111/import"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].source").value("PLATSBANKEN"))
                .andExpect(jsonPath("$[0].status").value("INTERESTED"));
    }

    @Test
    void uniqueIndex_preventsDuplicateExternalIds_evenWithoutTheServiceCheck() {
        JobApplication first = new JobApplication("Jobb A", "Acme AB", ApplicationSource.PLATSBANKEN);
        first.setExternalId("555");
        repository.save(first);

        JobApplication duplicate = new JobApplication("Jobb B", "Acme AB", ApplicationSource.PLATSBANKEN);
        duplicate.setExternalId("555");

        assertThatThrownBy(() -> repository.save(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void manualApplications_canAllHaveNullExternalId() {
        repository.save(new JobApplication("Jobb A", "Acme AB", ApplicationSource.MANUAL));
        repository.save(new JobApplication("Jobb B", "Beta AB", ApplicationSource.MANUAL));

        assertThat(repository.findAll()).hasSize(2);
    }
}
