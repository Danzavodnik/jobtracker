package se.danzavodnik.jobtracker.auth;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import se.danzavodnik.jobtracker.TestcontainersConfiguration;
import se.danzavodnik.jobtracker.user.AppUser;
import se.danzavodnik.jobtracker.user.AppUserRepository;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Inloggningen på riktigt: registrering, Argon2, JWT-signering och -validering, refresh-rotation
 * och spärr mot lösenordsgissning. Här används inga genvägar – tokens skapas och valideras av appen.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthIntegrationTest {

    private static final String PASSWORD = "ett-tillrackligt-langt-losenord";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository userRepository;

    @BeforeEach
    void cleanDatabase() {
        userRepository.deleteAll();
    }

    // ---------- hjälpmetoder ----------

    private void register(String email, String password) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "%s"}
                                """.formatted(email, password)))
                .andExpect(status().isCreated());
    }

    private MvcResult login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "%s"}
                                """.formatted(email, password)))
                .andReturn();
    }

    private String json(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    private MvcResult refresh(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken": "%s"}
                                """.formatted(refreshToken)))
                .andReturn();
    }

    // ---------- registrering och inloggning ----------

    @Test
    void register_login_andCallProtectedEndpoint() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "Anna@Example.com", "password": "%s"}
                                """.formatted(PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("anna@example.com"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        MvcResult login = login("anna@example.com", PASSWORD);
        assertThat(login.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(login, "$.tokenType")).isEqualTo("Bearer");
        String accessToken = json(login, "$.accessToken");

        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("anna@example.com"));
    }

    @Test
    void password_isStoredAsArgon2idHash_withOwaspParameters() throws Exception {
        register("anna@example.com", PASSWORD);

        AppUser user = userRepository.findByEmail("anna@example.com").orElseThrow();
        assertThat(user.getPasswordHash())
                .startsWith("$argon2id$")
                .contains("m=19456,t=2,p=1")
                .doesNotContain(PASSWORD);
    }

    @Test
    void login_isCaseInsensitiveOnEmail() throws Exception {
        register("anna@example.com", PASSWORD);

        assertThat(login("ANNA@EXAMPLE.COM", PASSWORD).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void wrongPassword_andUnknownEmail_giveIdenticalResponses() throws Exception {
        register("anna@example.com", PASSWORD);

        MvcResult wrongPassword = login("anna@example.com", "fel-losenord-helt-enkelt");
        MvcResult unknownEmail = login("finns-inte@example.com", PASSWORD);

        assertThat(wrongPassword.getResponse().getStatus()).isEqualTo(401);
        assertThat(unknownEmail.getResponse().getStatus()).isEqualTo(401);
        assertThat(json(wrongPassword, "$.detail")).isEqualTo(json(unknownEmail, "$.detail"));
    }

    @Test
    void register_withTakenEmail_returns409_evenWithDifferentCase() throws Exception {
        register("anna@example.com", PASSWORD);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "ANNA@example.com", "password": "%s"}
                                """.formatted(PASSWORD)))
                .andExpect(status().isConflict());
    }

    @Test
    void register_withShortPassword_returns400() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "anna@example.com", "password": "kort"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    // ---------- skyddade endpoints ----------

    @Test
    void protectedEndpoint_withoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpoint_withGarbageToken_returns401() throws Exception {
        mockMvc.perform(get("/api/applications").header(HttpHeaders.AUTHORIZATION, "Bearer inte.en.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpoint_withTokenSignedByAnotherKey_returns401() throws Exception {
        register("anna@example.com", PASSWORD);
        Long userId = userRepository.findByEmail("anna@example.com").orElseThrow().getId();

        // En angripare som inte känner till vår hemliga nyckel försöker förfalska ett token
        var attackerKey = new SecretKeySpec("attackers-own-key-at-least-32-bytes".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var forger = new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(attackerKey));
        Instant now = Instant.now();
        String forged = forger.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder()
                        .issuer("jobtracker")
                        .subject(userId.toString())
                        .issuedAt(now)
                        .expiresAt(now.plus(Duration.ofMinutes(15)))
                        .build())).getTokenValue();

        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + forged))
                .andExpect(status().isUnauthorized());
    }

    // ---------- refresh tokens ----------

    @Test
    void refresh_rotatesTokens_andReusingOldTokenLogsOutEverywhere() throws Exception {
        register("anna@example.com", PASSWORD);
        String firstRefresh = json(login("anna@example.com", PASSWORD), "$.refreshToken");

        MvcResult rotated = refresh(firstRefresh);
        assertThat(rotated.getResponse().getStatus()).isEqualTo(200);
        String secondRefresh = json(rotated, "$.refreshToken");
        assertThat(secondRefresh).isNotEqualTo(firstRefresh);

        // Det gamla tokenet används igen – som om någon stulit det
        assertThat(refresh(firstRefresh).getResponse().getStatus()).isEqualTo(401);

        // Därför har även det nya tokenet återkallats
        assertThat(refresh(secondRefresh).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void logout_revokesRefreshToken() throws Exception {
        register("anna@example.com", PASSWORD);
        String refreshToken = json(login("anna@example.com", PASSWORD), "$.refreshToken");

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken": "%s"}
                                """.formatted(refreshToken)))
                .andExpect(status().isNoContent());

        assertThat(refresh(refreshToken).getResponse().getStatus()).isEqualTo(401);
    }

    // ---------- spärr mot lösenordsgissning ----------

    @Test
    void tooManyFailedLogins_returns429_evenWithTheCorrectPassword() throws Exception {
        register("rate@example.com", PASSWORD);

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .with(request -> { request.setRemoteAddr("10.9.9.9"); return request; })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email": "rate@example.com", "password": "fel-losenord-nummer-%d"}
                                    """.formatted(i)))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/auth/login")
                        .with(request -> { request.setRemoteAddr("10.9.9.9"); return request; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "rate@example.com", "password": "%s"}
                                """.formatted(PASSWORD)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "900"));
    }
}
