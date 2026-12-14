package se.danzavodnik.jobtracker.platsbanken;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import se.danzavodnik.jobtracker.auth.SecurityConfig;
import se.danzavodnik.jobtracker.jobapplication.ApplicationSource;
import se.danzavodnik.jobtracker.jobapplication.JobApplication;
import se.danzavodnik.jobtracker.platsbanken.dto.PlatsbankenAdResponse;
import se.danzavodnik.jobtracker.platsbanken.dto.PlatsbankenSearchResult;
import se.danzavodnik.jobtracker.platsbanken.search.JobSearchCriteria;
import se.danzavodnik.jobtracker.platsbanken.search.SortOrder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static se.danzavodnik.jobtracker.TestAuth.asUser;

@WebMvcTest(PlatsbankenController.class)
@Import(SecurityConfig.class)
class PlatsbankenControllerTest {

    private static final Long USER = 1L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PlatsbankenService service;

    // ---------- säkerhet ----------

    @Test
    void search_withoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/platsbanken/search").param("q", "java"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(service);
    }

    // ---------- search ----------

    @Test
    void search_returns200WithAds() throws Exception {
        when(service.search(USER, JobSearchCriteria.ofQuery("java"), 20, 0)).thenReturn(new PlatsbankenSearchResult(1, List.of(
                new PlatsbankenAdResponse("111", "Javautvecklare", "Acme AB", "Stockholm", "Stockholms län",
                        "Mjukvaruutvecklare", "Heltid", "Vanlig anställning", false, true,
                        LocalDateTime.of(2026, 12, 1, 8, 0), LocalDate.of(2026, 12, 31),
                        "https://arbetsformedlingen.se/platsbanken/annonser/111", false, null, null))));

        mockMvc.perform(get("/api/platsbanken/search").with(asUser(USER)).param("q", "java"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.ads[0].id").value("111"))
                .andExpect(jsonPath("$.ads[0].employer").value("Acme AB"))
                .andExpect(jsonPath("$.ads[0].deadline").value("2026-12-31"))
                .andExpect(jsonPath("$.ads[0].alreadyImported").value(false))
                .andExpect(jsonPath("$.ads[0].published").value("2026-12-01T08:00:00"));
    }

    @Test
    void search_withoutQuery_showsNewestAds() throws Exception {
        JobSearchCriteria newest = JobSearchCriteria.ofQuery(null);
        when(service.search(USER, newest, 20, 0)).thenReturn(new PlatsbankenSearchResult(0, List.of()));

        mockMvc.perform(get("/api/platsbanken/search").with(asUser(USER)))
                .andExpect(status().isOk());

        verify(service).search(USER, newest, 20, 0);
    }

    @Test
    void search_passesAllFiltersToService() throws Exception {
        when(service.search(eq(USER), any(), anyInt(), anyInt())).thenReturn(new PlatsbankenSearchResult(0, List.of()));

        mockMvc.perform(get("/api/platsbanken/search").with(asUser(USER))
                        .param("q", "lager")
                        .param("municipality", "otaF_bQY_4ZD", "AvNB_uwa_6n6")
                        .param("region", "zBon_eET_fFU")
                        .param("noDrivingLicense", "true")
                        .param("noExperience", "true")
                        .param("worktimeExtent", "6YE1_gAC_R2G")
                        .param("employmentType", "PFZr_Syz_cUq")
                        .param("remoteOnly", "true")
                        .param("publishedWithinDays", "7")
                        .param("sort", "NEWEST"))
                .andExpect(status().isOk());

        verify(service).search(USER, new JobSearchCriteria("lager",
                List.of("otaF_bQY_4ZD", "AvNB_uwa_6n6"), List.of("zBon_eET_fFU"), true, true,
                List.of("6YE1_gAC_R2G"), List.of("PFZr_Syz_cUq"), true, false, 7, SortOrder.NEWEST), 20, 0);
    }

    @Test
    void search_returns400_forInvalidLocationId() throws Exception {
        mockMvc.perform(get("/api/platsbanken/search").with(asUser(USER))
                        .param("municipality", "<script>"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void search_returns400_forUnknownSortOrder() throws Exception {
        mockMvc.perform(get("/api/platsbanken/search").with(asUser(USER)).param("sort", "CHEAPEST"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void search_returns400_whenPublishedWithinDaysIsOutOfRange() throws Exception {
        mockMvc.perform(get("/api/platsbanken/search").with(asUser(USER)).param("publishedWithinDays", "999"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void search_returns400_whenLimitIsTooLarge() throws Exception {
        mockMvc.perform(get("/api/platsbanken/search").with(asUser(USER)).param("q", "java").param("limit", "500"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void search_returns502_whenPlatsbankenIsDown() throws Exception {
        when(service.search(USER, JobSearchCriteria.ofQuery("java"), 20, 0))
                .thenThrow(new PlatsbankenUnavailableException("down", new RuntimeException()));

        mockMvc.perform(get("/api/platsbanken/search").with(asUser(USER)).param("q", "java"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502));
    }

    // ---------- import ----------

    @Test
    void import_returns201WithLocationOfNewApplication() throws Exception {
        JobApplication imported = new JobApplication(USER, "Javautvecklare", "Acme AB", ApplicationSource.PLATSBANKEN);
        ReflectionTestUtils.setField(imported, "id", 42L);
        when(service.importAd(USER, "111")).thenReturn(imported);

        mockMvc.perform(post("/api/platsbanken/ads/111/import").with(asUser(USER)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/applications/42")))
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.source").value("PLATSBANKEN"));
    }

    @Test
    void import_returns409_whenAlreadyImported() throws Exception {
        when(service.importAd(USER, "111")).thenThrow(new AdAlreadyImportedException("111"));

        mockMvc.perform(post("/api/platsbanken/ads/111/import").with(asUser(USER)))
                .andExpect(status().isConflict());
    }

    @Test
    void import_returns404_whenAdDoesNotExist() throws Exception {
        when(service.importAd(USER, "999")).thenThrow(new PlatsbankenAdNotFoundException("999"));

        mockMvc.perform(post("/api/platsbanken/ads/999/import").with(asUser(USER)))
                .andExpect(status().isNotFound());
    }
}
