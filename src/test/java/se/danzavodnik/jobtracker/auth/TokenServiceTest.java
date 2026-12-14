package se.danzavodnik.jobtracker.auth;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import se.danzavodnik.jobtracker.auth.dto.TokenResponse;
import se.danzavodnik.jobtracker.user.AppUser;
import se.danzavodnik.jobtracker.user.AppUserRepository;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Använder en RIKTIG JWT-encoder och decoder (inga mockar för dem), så att testet bevisar
 * att tokens som skapas faktiskt går att läsa och innehåller rätt uppgifter.
 */
@ExtendWith(MockitoExtension.class)
class TokenServiceTest {

    private static final SecretKey KEY = new SecretKeySpec(
            "test-key-that-is-at-least-32-bytes!!".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    private static final JwtProperties PROPERTIES =
            new JwtProperties("", "jobtracker", Duration.ofMinutes(15), Duration.ofDays(14));

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private AppUserRepository userRepository;

    private MutableClock clock;
    private TokenService tokenService;
    private JwtDecoder decoder;
    private AppUser user;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.now());
        tokenService = new TokenService(
                new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(KEY)),
                PROPERTIES, refreshTokenRepository, userRepository, clock);
        decoder = NimbusJwtDecoder.withSecretKey(KEY).macAlgorithm(MacAlgorithm.HS256).build();

        user = new AppUser("anna@example.com", "HASH");
        ReflectionTestUtils.setField(user, "id", 42L);
    }

    @Test
    void issueTokens_createsReadableJwt_withUserIdEmailIssuerAndExpiry() {
        TokenResponse tokens = tokenService.issueTokens(user);

        Jwt jwt = decoder.decode(tokens.accessToken());
        assertThat(jwt.getSubject()).isEqualTo("42");
        assertThat(jwt.getClaimAsString("email")).isEqualTo("anna@example.com");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("jobtracker");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
        assertThat(tokens.tokenType()).isEqualTo("Bearer");
        assertThat(tokens.expiresIn()).isEqualTo(900);
    }

    @Test
    void issueTokens_storesOnlyTheHashOfTheRefreshToken() {
        TokenResponse tokens = tokenService.issueTokens(user);

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        RefreshToken stored = captor.getValue();

        assertThat(stored.getTokenHash()).isNotEqualTo(tokens.refreshToken());
        assertThat(stored.getTokenHash()).isEqualTo(TokenService.hash(tokens.refreshToken()));
        assertThat(stored.getUserId()).isEqualTo(42L);
        assertThat(stored.getExpiresAt()).isEqualTo(clock.instant().plus(Duration.ofDays(14)));
    }

    @Test
    void rotate_revokesOldToken_andIssuesNewPair() {
        Instant now = clock.instant();
        RefreshToken stored = new RefreshToken(42L, TokenService.hash("old-token"), now, now.plus(Duration.ofDays(14)));
        when(refreshTokenRepository.findByTokenHash(TokenService.hash("old-token"))).thenReturn(Optional.of(stored));
        when(userRepository.findById(42L)).thenReturn(Optional.of(user));

        TokenResponse tokens = tokenService.rotate("old-token");

        assertThat(stored.isRevoked()).isTrue();
        assertThat(tokens.refreshToken()).isNotEqualTo("old-token");
        assertThat(decoder.decode(tokens.accessToken()).getSubject()).isEqualTo("42");
    }

    @Test
    void rotate_withAlreadyRevokedToken_revokesAllUserTokens() {
        // Ett återkallat token används igen = troligen stulet. Alla användarens sessioner avslutas.
        Instant now = clock.instant();
        RefreshToken stored = new RefreshToken(42L, TokenService.hash("stolen"), now, now.plus(Duration.ofDays(14)));
        stored.revoke(now);
        when(refreshTokenRepository.findByTokenHash(TokenService.hash("stolen"))).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> tokenService.rotate("stolen"))
                .isInstanceOf(InvalidRefreshTokenException.class);

        verify(refreshTokenRepository).revokeAllForUser(eq(42L), any(Instant.class));
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void rotate_withExpiredToken_throws() {
        Instant now = clock.instant();
        RefreshToken expired = new RefreshToken(42L, TokenService.hash("expired"),
                now.minus(Duration.ofDays(15)), now.minus(Duration.ofDays(1)));
        when(refreshTokenRepository.findByTokenHash(TokenService.hash("expired"))).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> tokenService.rotate("expired"))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void rotate_withUnknownToken_throws() {
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tokenService.rotate("does-not-exist"))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void revoke_marksTokenAsRevoked() {
        Instant now = clock.instant();
        RefreshToken stored = new RefreshToken(42L, TokenService.hash("logout-me"), now, now.plus(Duration.ofDays(14)));
        when(refreshTokenRepository.findByTokenHash(TokenService.hash("logout-me"))).thenReturn(Optional.of(stored));

        tokenService.revoke("logout-me");

        assertThat(stored.isRevoked()).isTrue();
    }
}
