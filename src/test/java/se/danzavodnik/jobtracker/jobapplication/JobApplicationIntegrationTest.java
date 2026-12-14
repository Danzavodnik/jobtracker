package se.danzavodnik.jobtracker.jobapplication;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import se.danzavodnik.jobtracker.TestAuth;
import se.danzavodnik.jobtracker.TestcontainersConfiguration;
import se.danzavodnik.jobtracker.user.AppUserRepository;

import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static se.danzavodnik.jobtracker.TestAuth.asUser;

/**
 * Hela kedjan på riktigt: HTTP -> säkerhet -> controller -> service -> repository -> PostgreSQL (i Docker).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class JobApplicationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JobApplicationRepository repository;

    @Autowired
    private AppUserRepository userRepository;

    private Long userId;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();   // tar bort all data via ON DELETE CASCADE
        userId = TestAuth.createUser(userRepository, "anna@example.com").getId();
    }

    @Test
    void create_savesApplicationInDatabase_withOwner() throws Exception {
        mockMvc.perform(post("/api/applications").with(asUser(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Javautvecklare", "company": "Acme AB", "deadline": "2026-12-31"}
                                """))
                .andExpect(status().isCreated());

        List<JobApplication> saved = repository.findAll();
        assertThat(saved).hasSize(1);

        JobApplication application = saved.get(0);
        assertThat(application.getOwnerId()).isEqualTo(userId);
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.INTERESTED);
        assertThat(application.getSource()).isEqualTo(ApplicationSource.MANUAL);
        assertThat(application.getCreatedAt()).isNotNull();
        assertThat(application.getUpdatedAt()).isNotNull();
    }

    @Test
    void updateStatus_isPersisted_andUpdatesTimestamp() throws Exception {
        JobApplication saved = repository.save(
                new JobApplication(userId, "Javautvecklare", "Acme AB", ApplicationSource.MANUAL));

        mockMvc.perform(patch("/api/applications/" + saved.getId() + "/status").with(asUser(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "INTERVIEW"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INTERVIEW"));

        JobApplication reloaded = repository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(ApplicationStatus.INTERVIEW);
        assertThat(reloaded.getUpdatedAt()).isAfterOrEqualTo(saved.getUpdatedAt());
        // PostgreSQL sparar tid med mikrosekunders precision, därför "nära" i stället för exakt lika
        assertThat(reloaded.getCreatedAt()).isCloseTo(saved.getCreatedAt(), within(1, ChronoUnit.MILLIS));
    }

    @Test
    void filterByStatus_returnsOnlyMatchingApplications() throws Exception {
        JobApplication applied = new JobApplication(userId, "Sökt jobb", "Acme AB", ApplicationSource.MANUAL);
        applied.setStatus(ApplicationStatus.APPLIED);
        repository.save(applied);
        repository.save(new JobApplication(userId, "Intressant jobb", "Beta AB", ApplicationSource.MANUAL));

        mockMvc.perform(get("/api/applications").param("status", "APPLIED").with(asUser(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].company").value("Acme AB"));
    }

    @Test
    void delete_removesRowFromDatabase() throws Exception {
        JobApplication saved = repository.save(
                new JobApplication(userId, "Javautvecklare", "Acme AB", ApplicationSource.MANUAL));

        mockMvc.perform(delete("/api/applications/" + saved.getId()).with(asUser(userId)))
                .andExpect(status().isNoContent());

        assertThat(repository.findById(saved.getId())).isEmpty();
    }

    @Test
    void getById_returns404_forUnknownId() throws Exception {
        mockMvc.perform(get("/api/applications/999999").with(asUser(userId)))
                .andExpect(status().isNotFound());
    }
}
