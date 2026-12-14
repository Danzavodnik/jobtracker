package se.danzavodnik.jobtracker.common;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import se.danzavodnik.jobtracker.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Det som ska vara öppet utan inloggning är öppet – och inget annat.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PublicEndpointsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthCheck_isPublic_andReportsUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());   // inga interna detaljer
    }

    @Test
    void otherActuatorEndpoints_areNotExposed() throws Exception {
        int status = mockMvc.perform(get("/actuator/env")).andReturn().getResponse().getStatus();

        assertThat(status).isIn(401, 404);
    }

    @Test
    void openApiDocumentation_isPublic_andDescribesBearerAuth() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Jobtracker API")))
                .andExpect(content().string(containsString("bearerAuth")))
                .andExpect(content().string(containsString("/api/applications")));
    }

    @Test
    void swaggerUi_isPublic() throws Exception {
        int status = mockMvc.perform(get("/swagger-ui.html")).andReturn().getResponse().getStatus();

        assertThat(status).isBetween(200, 399);
    }

    @Test
    void apiItself_stillRequiresLogin() throws Exception {
        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isUnauthorized());
    }
}
