package se.danzavodnik.jobtracker.account;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import se.danzavodnik.jobtracker.TestcontainersConfiguration;
import se.danzavodnik.jobtracker.auth.RefreshTokenRepository;
import se.danzavodnik.jobtracker.jobapplication.JobApplicationRepository;
import se.danzavodnik.jobtracker.savedsearch.SavedSearch;
import se.danzavodnik.jobtracker.savedsearch.SavedSearchRepository;
import se.danzavodnik.jobtracker.user.AppUserRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * GDPR i praktiken: användaren kan få ut all sin data och radera sitt konto.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AccountIntegrationTest {

    private static final String PASSWORD = "ett-tillrackligt-langt-losenord";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private JobApplicationRepository applicationRepository;

    @Autowired
    private SavedSearchRepository savedSearchRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    private String accessToken;
    private Long userId;

    @BeforeEach
    void setUp() throws Exception {
        userRepository.deleteAll();

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "anna@example.com", "password": "%s"}
                                """.formatted(PASSWORD)))
                .andExpect(status().isCreated());

        String loginJson = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "anna@example.com", "password": "%s"}
                                """.formatted(PASSWORD)))
                .andReturn().getResponse().getContentAsString();
        accessToken = JsonPath.read(loginJson, "$.accessToken");
        userId = userRepository.findByEmail("anna@example.com").orElseThrow().getId();

        // Lite data att exportera och radera
        mockMvc.perform(post("/api/applications").header(HttpHeaders.AUTHORIZATION, bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Javautvecklare", "company": "Acme AB", "notes": "Ring HR pa fredag"}
                                """))
                .andExpect(status().isCreated());
        savedSearchRepository.save(new SavedSearch(userId, "Java", "java stockholm"));
    }

    private String bearer() {
        return "Bearer " + accessToken;
    }

    @Test
    void export_containsAllOfTheUsersData_asDownloadableJson() throws Exception {
        mockMvc.perform(get("/api/me/export").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("attachment")))
                .andExpect(jsonPath("$.account.email").value("anna@example.com"))
                .andExpect(jsonPath("$.applications.length()").value(1))
                .andExpect(jsonPath("$.applications[0].notes").value("Ring HR pa fredag"))
                .andExpect(jsonPath("$.savedSearches[0].query").value("java stockholm"))
                .andExpect(jsonPath("$.account.passwordHash").doesNotExist());
    }

    @Test
    void delete_withWrongPassword_returns403_andKeepsEverything() throws Exception {
        mockMvc.perform(delete("/api/me").header(HttpHeaders.AUTHORIZATION, bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"password": "fel-losenord"}
                                """))
                .andExpect(status().isForbidden());

        assertThat(userRepository.existsById(userId)).isTrue();
        assertThat(applicationRepository.findByOwnerIdOrderByCreatedAtDesc(userId)).hasSize(1);
    }

    @Test
    void delete_withCorrectPassword_removesAccountAndAllData() throws Exception {
        mockMvc.perform(delete("/api/me").header(HttpHeaders.AUTHORIZATION, bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"password": "%s"}
                                """.formatted(PASSWORD)))
                .andExpect(status().isNoContent());

        assertThat(userRepository.existsById(userId)).isFalse();
        assertThat(applicationRepository.findByOwnerIdOrderByCreatedAtDesc(userId)).isEmpty();
        assertThat(savedSearchRepository.findByOwnerIdOrderByCreatedAtDesc(userId)).isEmpty();
        assertThat(refreshTokenRepository.findByUserId(userId)).isEmpty();

        // Access token är fortfarande giltigt i max 15 min, men det finns inget konto kvar att nå
        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isNotFound());
    }
}
