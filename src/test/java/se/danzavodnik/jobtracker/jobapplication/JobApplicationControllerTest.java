package se.danzavodnik.jobtracker.jobapplication;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import se.danzavodnik.jobtracker.auth.SecurityConfig;

import java.util.List;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static se.danzavodnik.jobtracker.TestAuth.asUser;

/**
 * @Import(SecurityConfig.class): utan den använder testet Spring Boots standardsäkerhet
 * i stället för våra egna regler.
 */
@WebMvcTest(JobApplicationController.class)
@Import(SecurityConfig.class)
class JobApplicationControllerTest {

    private static final Long USER = 1L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JobApplicationService service;

    /** Skapar en entitet med ett id, som om den hade sparats i databasen. */
    private JobApplication application(Long id, String title) {
        JobApplication application = new JobApplication(USER, title, "Acme AB", ApplicationSource.MANUAL);
        ReflectionTestUtils.setField(application, "id", id);
        return application;
    }

    // ---------- säkerhet ----------

    @Test
    void request_withoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(service);
    }

    // ---------- GET ----------

    @Test
    void getAll_returns200AndList_forLoggedInUser() throws Exception {
        when(service.findAll(USER, null)).thenReturn(List.of(application(1L, "Javautvecklare"), application(2L, "Backendutvecklare")));

        mockMvc.perform(get("/api/applications").with(asUser(USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].title").value("Javautvecklare"))
                .andExpect(jsonPath("$[0].status").value("INTERESTED"));
    }

    @Test
    void getAll_withStatusParam_passesUserAndStatusToService() throws Exception {
        when(service.findAll(USER, ApplicationStatus.APPLIED)).thenReturn(List.of());

        mockMvc.perform(get("/api/applications").param("status", "APPLIED").with(asUser(USER)))
                .andExpect(status().isOk());

        verify(service).findAll(USER, ApplicationStatus.APPLIED);
    }

    @Test
    void getAll_withInvalidStatus_returns400() throws Exception {
        mockMvc.perform(get("/api/applications").param("status", "HIRED").with(asUser(USER)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getById_returns404_whenMissing() throws Exception {
        when(service.findById(USER, 99L)).thenThrow(new JobApplicationNotFoundException(99L));

        mockMvc.perform(get("/api/applications/99").with(asUser(USER)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    // ---------- POST ----------

    @Test
    void create_returns201WithLocationHeader() throws Exception {
        when(service.create(eq(USER), any())).thenReturn(application(7L, "Javautvecklare"));

        mockMvc.perform(post("/api/applications").with(asUser(USER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Javautvecklare", "company": "Acme AB"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/applications/7")))
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.source").value("MANUAL"));
    }

    @Test
    void create_returns400_whenTitleAndCompanyAreMissing() throws Exception {
        mockMvc.perform(post("/api/applications").with(asUser(USER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "", "location": "Stockholm"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists())
                .andExpect(jsonPath("$.errors.company").exists());

        verify(service, never()).create(any(), any());
    }

    // ---------- PATCH ----------

    @Test
    void updateStatus_returns200WithNewStatus() throws Exception {
        JobApplication updated = application(1L, "Javautvecklare");
        updated.setStatus(ApplicationStatus.APPLIED);
        when(service.updateStatus(USER, 1L, ApplicationStatus.APPLIED)).thenReturn(updated);

        mockMvc.perform(patch("/api/applications/1/status").with(asUser(USER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "APPLIED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"));
    }

    @Test
    void updateStatus_returns400_forUnknownStatus() throws Exception {
        mockMvc.perform(patch("/api/applications/1/status").with(asUser(USER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "HIRED"}
                                """))
                .andExpect(status().isBadRequest());

        verify(service, never()).updateStatus(any(), any(), any());
    }

    // ---------- DELETE ----------

    @Test
    void delete_returns204() throws Exception {
        mockMvc.perform(delete("/api/applications/1").with(asUser(USER)))
                .andExpect(status().isNoContent());

        verify(service).delete(USER, 1L);
    }
}
