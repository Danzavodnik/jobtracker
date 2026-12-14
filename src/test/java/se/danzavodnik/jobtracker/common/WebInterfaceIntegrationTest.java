package se.danzavodnik.jobtracker.common;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import se.danzavodnik.jobtracker.TestcontainersConfiguration;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Webbgränssnittets filer ska gå att hämta utan inloggning – annars kan man inte ens se inloggningsformuläret.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class WebInterfaceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void startPage_isPublic() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk());
    }

    @Test
    void indexHtml_containsTheLoginForm() throws Exception {
        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("login-form")));
    }

    @Test
    void scriptAndStyles_arePublic() throws Exception {
        mockMvc.perform(get("/assets/app.js")).andExpect(status().isOk());
        mockMvc.perform(get("/assets/styles.css")).andExpect(status().isOk());
    }

    @Test
    void frontendScript_neverUsesInnerHtml() throws Exception {
        // Skydd mot XSS: all data från API:et ska läggas in som text
        mockMvc.perform(get("/assets/app.js"))
                .andExpect(content().string(not(containsString(".innerHTML"))));
    }
}
