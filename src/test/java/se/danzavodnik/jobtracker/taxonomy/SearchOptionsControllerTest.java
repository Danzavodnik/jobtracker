package se.danzavodnik.jobtracker.taxonomy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import se.danzavodnik.jobtracker.auth.SecurityConfig;
import se.danzavodnik.jobtracker.taxonomy.dto.SearchOptions;
import se.danzavodnik.jobtracker.taxonomy.dto.SearchOptions.Option;
import se.danzavodnik.jobtracker.taxonomy.dto.SearchOptions.RegionOption;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static se.danzavodnik.jobtracker.TestAuth.asUser;

@WebMvcTest(SearchOptionsController.class)
@Import(SecurityConfig.class)
class SearchOptionsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SearchOptionsService service;

    @Test
    void returnsRegionsWithMunicipalities() throws Exception {
        when(service.getOptions()).thenReturn(new SearchOptions(
                List.of(new RegionOption("zBon_eET_fFU", "Uppsala län", List.of(new Option("otaF_bQY_4ZD", "Uppsala")))),
                List.of(new Option("6YE1_gAC_R2G", "Heltid")),
                List.of()));

        mockMvc.perform(get("/api/search-options").with(asUser(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regions[0].label").value("Uppsala län"))
                .andExpect(jsonPath("$.regions[0].municipalities[0].id").value("otaF_bQY_4ZD"))
                .andExpect(jsonPath("$.worktimeExtents[0].label").value("Heltid"));
    }

    @Test
    void returns502_whenTheTaxonomyIsDown() throws Exception {
        when(service.getOptions()).thenThrow(new TaxonomyUnavailableException("down", new RuntimeException()));

        mockMvc.perform(get("/api/search-options").with(asUser(1L)))
                .andExpect(status().isBadGateway());
    }

    @Test
    void requiresLogin() throws Exception {
        mockMvc.perform(get("/api/search-options")).andExpect(status().isUnauthorized());
    }
}
