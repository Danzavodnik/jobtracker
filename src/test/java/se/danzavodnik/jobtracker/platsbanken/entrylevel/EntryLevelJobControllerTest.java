package se.danzavodnik.jobtracker.platsbanken.entrylevel;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import se.danzavodnik.jobtracker.auth.SecurityConfig;
import se.danzavodnik.jobtracker.platsbanken.entrylevel.dto.EntryLevelAdResponse;
import se.danzavodnik.jobtracker.platsbanken.entrylevel.dto.EntryLevelSearchResult;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static se.danzavodnik.jobtracker.TestAuth.asUser;

@WebMvcTest(EntryLevelJobController.class)
@Import(SecurityConfig.class)
class EntryLevelJobControllerTest {

    private static final Long USER = 1L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EntryLevelJobService service;

    @Test
    void search_returnsAdsWarningsAndExclusionStats() throws Exception {
        when(service.search(USER, JobProfile.RETAIL, List.of(), List.of(), 20)).thenReturn(new EntryLevelSearchResult(
                JobProfile.RETAIL,
                List.of(new EntryLevelAdResponse("1", "Butiksbiträde", "Acme AB", "Umea", "Butikssäljare",
                        null, null, null, null, "https://example.com", List.of(AdWarning.UNKNOWN_SCOPE), false)),
                37,
                Map.of(ExclusionReason.TELEMARKETING, 3)));

        mockMvc.perform(get("/api/platsbanken/entry-level").param("profile", "RETAIL").with(asUser(USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile").value("RETAIL"))
                .andExpect(jsonPath("$.ads[0].warnings[0]").value("UNKNOWN_SCOPE"))
                .andExpect(jsonPath("$.scanned").value(37))
                .andExpect(jsonPath("$.excluded.TELEMARKETING").value(3));
    }

    @Test
    void search_withoutProfile_usesAll() throws Exception {
        when(service.search(USER, JobProfile.ALL, List.of(), List.of(), 20))
                .thenReturn(new EntryLevelSearchResult(JobProfile.ALL, List.of(), 0, Map.of()));

        mockMvc.perform(get("/api/platsbanken/entry-level").with(asUser(USER)))
                .andExpect(status().isOk());

        verify(service).search(USER, JobProfile.ALL, 20);
    }

    @Test
    void search_withUnknownProfile_returns400() throws Exception {
        mockMvc.perform(get("/api/platsbanken/entry-level").param("profile", "ASTRONAUT").with(asUser(USER)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void search_withTooLargeLimit_returns400() throws Exception {
        mockMvc.perform(get("/api/platsbanken/entry-level").param("limit", "500").with(asUser(USER)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void search_withoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/platsbanken/entry-level"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void profiles_listsAllProfiles() throws Exception {
        mockMvc.perform(get("/api/platsbanken/entry-level/profiles").with(asUser(USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(JobProfile.values().length))
                .andExpect(jsonPath("$[?(@.id == 'CONSTRUCTION')].label").value("Bygg och fasadputs"));
    }
}
