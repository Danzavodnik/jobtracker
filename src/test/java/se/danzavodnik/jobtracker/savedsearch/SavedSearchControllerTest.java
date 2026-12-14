package se.danzavodnik.jobtracker.savedsearch;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import se.danzavodnik.jobtracker.auth.SecurityConfig;
import se.danzavodnik.jobtracker.savedsearch.dto.RunResult;
import se.danzavodnik.jobtracker.savedsearch.dto.SavedSearchHitResponse;
import se.danzavodnik.jobtracker.savedsearch.dto.SavedSearchResponse;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static se.danzavodnik.jobtracker.TestAuth.asUser;

@WebMvcTest(SavedSearchController.class)
@Import(SecurityConfig.class)
class SavedSearchControllerTest {

    private static final Long USER = 1L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SavedSearchService service;

    @Test
    void request_withoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/saved-searches"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(service);
    }

    @Test
    void getAll_returnsSearchesWithUnseenCount() throws Exception {
        when(service.findAll(USER)).thenReturn(List.of(
                new SavedSearchResponse(1L, "Java i Stockholm", "java stockholm", List.of(), List.of(), List.of(), List.of(),
                        false, false, false, false, null, Instant.now(), 3)));

        mockMvc.perform(get("/api/saved-searches").with(asUser(USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Java i Stockholm"))
                .andExpect(jsonPath("$[0].unseenHits").value(3));
    }

    @Test
    void create_returns201WithLocation() throws Exception {
        SavedSearch created = new SavedSearch(USER, "Java i Stockholm", "java stockholm");
        ReflectionTestUtils.setField(created, "id", 5L);
        when(service.create(eq(USER), any())).thenReturn(created);

        mockMvc.perform(post("/api/saved-searches").with(asUser(USER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Java i Stockholm", "query": "java stockholm"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/saved-searches/5")))
                .andExpect(jsonPath("$.unseenHits").value(0));
    }

    @Test
    void create_returns400_whenFieldsAreBlank() throws Exception {
        mockMvc.perform(post("/api/saved-searches").with(asUser(USER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "", "query": " "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists());

        verify(service, never()).create(any(), any());
    }

    @Test
    void run_returnsNumberOfNewHits() throws Exception {
        when(service.run(USER, 1L)).thenReturn(new RunResult(1L, 7));

        mockMvc.perform(post("/api/saved-searches/1/run").with(asUser(USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newHits").value(7));
    }

    @Test
    void getHits_passesOnlyUnseenFlag() throws Exception {
        when(service.findHits(USER, 1L, true)).thenReturn(List.of(new SavedSearchHitResponse(
                10L, "111", "Javautvecklare", "Acme AB", "Stockholm",
                LocalDate.of(2026, 12, 31), "https://example.com", null, false, Instant.now())));

        mockMvc.perform(get("/api/saved-searches/1/hits").with(asUser(USER)).param("onlyUnseen", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].adId").value("111"))
                .andExpect(jsonPath("$[0].seen").value(false));

        verify(service).findHits(USER, 1L, true);
    }

    @Test
    void markSeen_returns204() throws Exception {
        mockMvc.perform(post("/api/saved-searches/1/hits/mark-seen").with(asUser(USER)))
                .andExpect(status().isNoContent());

        verify(service).markAllSeen(USER, 1L);
    }

    @Test
    void unknownSearch_returns404() throws Exception {
        when(service.run(USER, 99L)).thenThrow(new SavedSearchNotFoundException(99L));

        mockMvc.perform(post("/api/saved-searches/99/run").with(asUser(USER)))
                .andExpect(status().isNotFound());
    }

    @Test
    void delete_returns204() throws Exception {
        mockMvc.perform(delete("/api/saved-searches/1").with(asUser(USER)))
                .andExpect(status().isNoContent());

        verify(service).delete(USER, 1L);
    }
}
