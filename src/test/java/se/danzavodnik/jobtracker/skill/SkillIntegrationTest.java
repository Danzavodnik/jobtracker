package se.danzavodnik.jobtracker.skill;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import se.danzavodnik.jobtracker.TestAuth;
import se.danzavodnik.jobtracker.TestcontainersConfiguration;
import se.danzavodnik.jobtracker.platsbanken.PlatsbankenClient;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenSearchResponse;
import se.danzavodnik.jobtracker.user.AppUserRepository;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static se.danzavodnik.jobtracker.TestAuth.asUser;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SkillIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository userRepository;

    @MockitoBean
    private PlatsbankenClient platsbankenClient;

    private Long anna;
    private Long bertil;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        anna = TestAuth.createUser(userRepository, "anna@example.com").getId();
        bertil = TestAuth.createUser(userRepository, "bertil@example.com").getId();
    }

    private void putSkills(Long user, String json) throws Exception {
        mockMvc.perform(put("/api/me/skills").with(asUser(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk());
    }

    @Test
    void replaceSkills_cleansAndSortsAndCanBeReplacedAgain() throws Exception {
        mockMvc.perform(put("/api/me/skills").with(asUser(anna))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skills": ["SQL", " Java ", "java", "Spring Boot"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skills.length()").value(3))
                .andExpect(jsonPath("$.skills[0]").value("Java"));

        // Samma färdighet igen med annan stavning – det unika indexet får inte krocka
        putSkills(anna, """
                {"skills": ["JAVA", "Docker"]}
                """);

        mockMvc.perform(get("/api/me/skills").with(asUser(anna)))
                .andExpect(jsonPath("$.skills.length()").value(2))
                .andExpect(jsonPath("$.skills[0]").value("Docker"))
                .andExpect(jsonPath("$.skills[1]").value("JAVA"));
    }

    @Test
    void skills_belongToEachUser() throws Exception {
        putSkills(anna, """
                {"skills": ["Java"]}
                """);

        mockMvc.perform(get("/api/me/skills").with(asUser(bertil)))
                .andExpect(jsonPath("$.skills.length()").value(0));
    }

    @Test
    void tooManySkills_returns400() throws Exception {
        String thirtyOne = String.join(",", java.util.stream.IntStream.range(0, 31).mapToObj(i -> "\"skill" + i + "\"").toList());

        mockMvc.perform(put("/api/me/skills").with(asUser(anna))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skills\": [" + thirtyOne + "]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void platsbankenSearch_showsMatchScore_basedOnTheUsersSkills() throws Exception {
        putSkills(anna, """
                {"skills": ["Java", "SQL"]}
                """);
        PlatsbankenAd ad = new PlatsbankenAd("111", "Javautvecklare", null,
                new PlatsbankenAd.WorkplaceAddress("Stockholm", null, null), null, null, null, false,
                new PlatsbankenAd.Description("Vi använder Java dagligen."), null, null,
                null, null, null, null, null, null, null);
        when(platsbankenClient.search(eq("java"), anyInt(), anyInt()))
                .thenReturn(new PlatsbankenSearchResponse(new PlatsbankenSearchResponse.Total(1), List.of(ad)));

        mockMvc.perform(get("/api/platsbanken/search").param("q", "java").with(asUser(anna)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ads[0].matchScore").value(50))
                .andExpect(jsonPath("$.ads[0].matchedSkills[0]").value("Java"));

        // Bertil har inga färdigheter – då finns ingen poäng
        mockMvc.perform(get("/api/platsbanken/search").param("q", "java").with(asUser(bertil)))
                .andExpect(jsonPath("$.ads[0].matchScore").doesNotExist());
    }
}
