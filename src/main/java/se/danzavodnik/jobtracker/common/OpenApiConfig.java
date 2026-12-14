package se.danzavodnik.jobtracker.common;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Beskrivning av API:et som visas i Swagger UI.
 * "bearerAuth" gör att Swagger UI får en "Authorize"-knapp där man klistrar in sitt access token.
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    OpenAPI jobtrackerOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Jobtracker API")
                        .version("1.0")
                        .description("""
                                Track job applications, search Platsbanken (Arbetsförmedlingen) and get \
                                daily alerts for saved searches.

                                Log in with POST /api/auth/login, copy the accessToken and click Authorize."""))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }
}
