package se.danzavodnik.jobtracker.demo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import se.danzavodnik.jobtracker.TestcontainersConfiguration;
import se.danzavodnik.jobtracker.jobapplication.JobApplicationRepository;
import se.danzavodnik.jobtracker.savedsearch.SavedSearchRepository;
import se.danzavodnik.jobtracker.skill.SkillService;
import se.danzavodnik.jobtracker.user.AppUser;
import se.danzavodnik.jobtracker.user.AppUserRepository;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Demokontot är avstängt i testerna, så initieraren skapas här för hand med appens riktiga beans.
 * På så sätt delar testet Spring-kontext med de andra integrationstesterna.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class DemoDataInitializerIntegrationTest {

    private static final String EMAIL = "demo@jobtracker.example";
    private static final String PASSWORD = "demo-password-for-tests";

    @Autowired private MockMvc mockMvc;
    @Autowired private AppUserRepository userRepository;
    @Autowired private JobApplicationRepository applicationRepository;
    @Autowired private SavedSearchRepository savedSearchRepository;
    @Autowired private SkillService skillService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private Clock clock;

    private DemoDataInitializer initializer;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        initializer = new DemoDataInitializer(userRepository, applicationRepository, savedSearchRepository,
                skillService, passwordEncoder, clock, EMAIL, PASSWORD);
    }

    @Test
    void reset_createsDemoAccountWithFictionalData() {
        AppUser demo = initializer.resetDemoAccount();

        assertThat(applicationRepository.findByOwnerIdOrderByCreatedAtDesc(demo.getId())).hasSize(4);
        assertThat(savedSearchRepository.findByOwnerIdOrderByCreatedAtDesc(demo.getId())).hasSize(1);
        assertThat(skillService.getSkills(demo.getId())).contains("Java", "Spring Boot");
    }

    @Test
    void reset_twice_leavesExactlyOneFreshDemoAccount() {
        AppUser first = initializer.resetDemoAccount();
        AppUser second = initializer.resetDemoAccount();

        assertThat(userRepository.findAll()).hasSize(1);
        assertThat(applicationRepository.findByOwnerIdOrderByCreatedAtDesc(first.getId())).isEmpty();
        assertThat(applicationRepository.findByOwnerIdOrderByCreatedAtDesc(second.getId())).hasSize(4);
    }

    @Test
    void demoAccount_canLogIn() throws Exception {
        initializer.resetDemoAccount();

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "%s"}
                                """.formatted(EMAIL, PASSWORD)))
                .andExpect(status().isOk());
    }
}
