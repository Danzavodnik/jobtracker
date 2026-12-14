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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static se.danzavodnik.jobtracker.TestAuth.asUser;

/**
 * Den viktigaste säkerhetsegenskapen i appen: en användare kan aldrig läsa, ändra eller radera
 * någon annans data – inte ens om hen gissar rätt id.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OwnershipIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JobApplicationRepository repository;

    @Autowired
    private AppUserRepository userRepository;

    private Long anna;
    private Long bertil;
    private Long annasApplicationId;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        anna = TestAuth.createUser(userRepository, "anna@example.com").getId();
        bertil = TestAuth.createUser(userRepository, "bertil@example.com").getId();
        annasApplicationId = repository.save(
                new JobApplication(anna, "Annas hemliga jobb", "Acme AB", ApplicationSource.MANUAL)).getId();
    }

    @Test
    void otherUser_seesEmptyList() throws Exception {
        mockMvc.perform(get("/api/applications").with(asUser(bertil)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void otherUser_getsNotFound_evenWithTheCorrectId() throws Exception {
        mockMvc.perform(get("/api/applications/" + annasApplicationId).with(asUser(bertil)))
                .andExpect(status().isNotFound());
    }

    @Test
    void otherUser_cannotUpdate() throws Exception {
        mockMvc.perform(put("/api/applications/" + annasApplicationId).with(asUser(bertil))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Kapad", "company": "Ond AB"}
                                """))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/applications/" + annasApplicationId + "/status").with(asUser(bertil))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "REJECTED"}
                                """))
                .andExpect(status().isNotFound());

        JobApplication unchanged = repository.findById(annasApplicationId).orElseThrow();
        assertThat(unchanged.getTitle()).isEqualTo("Annas hemliga jobb");
        assertThat(unchanged.getStatus()).isEqualTo(ApplicationStatus.INTERESTED);
    }

    @Test
    void otherUser_cannotDelete() throws Exception {
        mockMvc.perform(delete("/api/applications/" + annasApplicationId).with(asUser(bertil)))
                .andExpect(status().isNotFound());

        assertThat(repository.existsById(annasApplicationId)).isTrue();
    }

    @Test
    void owner_canStillAccessTheirApplication() throws Exception {
        mockMvc.perform(get("/api/applications/" + annasApplicationId).with(asUser(anna)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Annas hemliga jobb"));
    }
}
