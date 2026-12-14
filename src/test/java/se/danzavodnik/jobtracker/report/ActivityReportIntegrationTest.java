package se.danzavodnik.jobtracker.report;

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
import se.danzavodnik.jobtracker.jobapplication.ApplicationSource;
import se.danzavodnik.jobtracker.jobapplication.ApplicationStatus;
import se.danzavodnik.jobtracker.jobapplication.JobApplication;
import se.danzavodnik.jobtracker.jobapplication.JobApplicationRepository;
import se.danzavodnik.jobtracker.user.AppUserRepository;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static se.danzavodnik.jobtracker.TestAuth.asUser;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ActivityReportIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JobApplicationRepository repository;

    @Autowired
    private AppUserRepository userRepository;

    private Long anna;
    private Long bertil;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        anna = TestAuth.createUser(userRepository, "anna@example.com").getId();
        bertil = TestAuth.createUser(userRepository, "bertil@example.com").getId();
    }

    private JobApplication applied(Long owner, String title, LocalDate date) {
        JobApplication application = new JobApplication(owner, title, "Exempel AB", ApplicationSource.MANUAL);
        application.changeStatus(ApplicationStatus.APPLIED, date);
        return repository.save(application);
    }

    @Test
    void report_containsOnlyTheMonthsApplications_andOnlyTheUsersOwn() throws Exception {
        applied(anna, "Lagerarbetare", LocalDate.of(2026, 11, 3));
        applied(anna, "Butiksbiträde", LocalDate.of(2026, 11, 28));
        applied(anna, "Oktoberjobbet", LocalDate.of(2026, 10, 31));
        applied(bertil, "Bertils jobb", LocalDate.of(2026, 11, 10));
        repository.save(new JobApplication(anna, "Bara intresserad", "Exempel AB", ApplicationSource.MANUAL));

        mockMvc.perform(get("/api/reports/activity").param("month", "2026-11").with(asUser(anna)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.rows[0].title").value("Lagerarbetare"))
                .andExpect(jsonPath("$.rows[1].title").value("Butiksbiträde"))
                .andExpect(jsonPath("$.submitFrom").value("2026-12-01"))
                .andExpect(jsonPath("$.submitTo").value("2026-12-14"));
    }

    @Test
    void csv_isDownloadedAsAttachment() throws Exception {
        applied(anna, "Lagerarbetare", LocalDate.of(2026, 11, 3));

        mockMvc.perform(get("/api/reports/activity/csv").param("month", "2026-11").with(asUser(anna)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("sokta-jobb-2026-11.csv")))
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string(containsString("Lagerarbetare")));
    }

    @Test
    void invalidMonth_returns400() throws Exception {
        mockMvc.perform(get("/api/reports/activity").param("month", "nästa-år").with(asUser(anna)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void report_requiresLogin() throws Exception {
        mockMvc.perform(get("/api/reports/activity")).andExpect(status().isUnauthorized());
    }

    @Test
    void markingAsApplied_logsTheDate_andTheDateCanBeCorrected() throws Exception {
        JobApplication saved = repository.save(
                new JobApplication(anna, "Lagerarbetare", "Exempel AB", ApplicationSource.PLATSBANKEN));

        mockMvc.perform(patch("/api/applications/" + saved.getId() + "/status").with(asUser(anna))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "APPLIED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appliedAt").isNotEmpty());

        mockMvc.perform(patch("/api/applications/" + saved.getId() + "/applied-date").with(asUser(anna))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"appliedAt": "2026-11-20"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appliedAt").value("2026-11-20"));

        assertThat(repository.findById(saved.getId()).orElseThrow().getAppliedAt())
                .isEqualTo(LocalDate.of(2026, 11, 20));
    }

    @Test
    void appliedDate_cannotBeInTheFuture() throws Exception {
        JobApplication saved = applied(anna, "Lagerarbetare", LocalDate.of(2026, 11, 3));

        mockMvc.perform(patch("/api/applications/" + saved.getId() + "/applied-date").with(asUser(anna))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"appliedAt": "2999-01-01"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void appliedDate_ofSomeoneElsesApplication_returns404() throws Exception {
        JobApplication annas = applied(anna, "Lagerarbetare", LocalDate.of(2026, 11, 3));

        mockMvc.perform(patch("/api/applications/" + annas.getId() + "/applied-date").with(asUser(bertil))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"appliedAt": "2026-11-20"}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    void spontaneousApplication_canBeLoggedDirectly() throws Exception {
        mockMvc.perform(post("/api/applications").with(asUser(anna))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Butiksbiträde", "company": "Exempelbutiken", "location": "Uppsala",
                                 "status": "APPLIED", "appliedAt": "2026-11-12", "spontaneous": true}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.source").value("SPONTANEOUS"))
                .andExpect(jsonPath("$.appliedAt").value("2026-11-12"));

        mockMvc.perform(get("/api/reports/activity").param("month", "2026-11").with(asUser(anna)))
                .andExpect(jsonPath("$.spontaneousCount").value(1));
    }
}
