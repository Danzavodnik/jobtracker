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
import se.danzavodnik.jobtracker.TestAuth;
import se.danzavodnik.jobtracker.TestcontainersConfiguration;
import se.danzavodnik.jobtracker.jobapplication.ApplicationSource;
import se.danzavodnik.jobtracker.jobapplication.JobApplication;
import se.danzavodnik.jobtracker.jobapplication.JobApplicationRepository;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;
import se.danzavodnik.jobtracker.user.AppUserRepository;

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
import static se.danzavodnik.jobtracker.TestAuth.asUser;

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

    @Autowired
    private AppUserRepository userRepository;

    @MockitoBean
    private PlatsbankenClient client;

    private Long anna;
    private Long bertil;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        anna = TestAuth.createUser(userRepository, "anna@example.com").getId();
        bertil = TestAuth.createUser(userRepository, "bertil@example.com").getId();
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
    void import_savesApplicationWithPlatsbankenSourceAndOwner() throws Exception {
        when(client.findAd("111")).thenReturn(Optional.of(ad("111")));

        mockMvc.perform(post("/api/platsbanken/ads/111/import").with(asUser(anna)))
                .andExpect(status().isCreated());

        List<JobApplication> saved = repository.findAll();
        assertThat(saved).hasSize(1);
        JobApplication application = saved.get(0);
        assertThat(application.getOwnerId()).isEqualTo(anna);
        assertThat(application.getSource()).isEqualTo(ApplicationSource.PLATSBANKEN);
        assertThat(application.getExternalId()).isEqualTo("111");
        assertThat(application.getLocation()).isEqualTo("Malmö");
        assertThat(application.getDeadline()).isEqualTo(LocalDate.of(2026, 12, 31));
    }

    @Test
    void importingSameAdTwice_returns409_andKeepsOneRow() throws Exception {
        when(client.findAd("111")).thenReturn(Optional.of(ad("111")));

        mockMvc.perform(post("/api/platsbanken/ads/111/import").with(asUser(anna)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/platsbanken/ads/111/import").with(asUser(anna)))
                .andExpect(status().isConflict());

        assertThat(repository.findAll()).hasSize(1);
        verify(client, times(1)).findAd("111");   // andra försöket stoppades innan HTTP-anropet
    }

    @Test
    void twoUsers_canImportTheSameAd() throws Exception {
        when(client.findAd("111")).thenReturn(Optional.of(ad("111")));

        mockMvc.perform(post("/api/platsbanken/ads/111/import").with(asUser(anna)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/platsbanken/ads/111/import").with(asUser(bertil)))
                .andExpect(status().isCreated());

        assertThat(repository.findAll())
                .extracting(JobApplication::getOwnerId)
                .containsExactlyInAnyOrder(anna, bertil);
    }

    @Test
    void importedAd_showsUpOnlyInOwnersList() throws Exception {
        when(client.findAd("111")).thenReturn(Optional.of(ad("111")));

        mockMvc.perform(post("/api/platsbanken/ads/111/import").with(asUser(anna)))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/applications").with(asUser(anna)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].source").value("PLATSBANKEN"));
        mockMvc.perform(get("/api/applications").with(asUser(bertil)))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void uniqueIndex_preventsDuplicateExternalIdsForSameOwner_evenWithoutTheServiceCheck() {
        JobApplication first = new JobApplication(anna, "Jobb A", "Acme AB", ApplicationSource.PLATSBANKEN);
        first.setExternalId("555");
        repository.save(first);

        JobApplication duplicate = new JobApplication(anna, "Jobb B", "Acme AB", ApplicationSource.PLATSBANKEN);
        duplicate.setExternalId("555");

        assertThatThrownBy(() -> repository.save(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void manualApplications_canAllHaveNullExternalId() {
        repository.save(new JobApplication(anna, "Jobb A", "Acme AB", ApplicationSource.MANUAL));
        repository.save(new JobApplication(anna, "Jobb B", "Beta AB", ApplicationSource.MANUAL));

        assertThat(repository.findAll()).hasSize(2);
    }
}
