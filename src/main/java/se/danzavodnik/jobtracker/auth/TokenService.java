package se.danzavodnik.jobtracker.auth;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.danzavodnik.jobtracker.auth.dto.TokenResponse;
import se.danzavodnik.jobtracker.user.AppUser;
import se.danzavodnik.jobtracker.user.AppUserRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Skapar och roterar tokens.
 *
 * Access token: kortlivad JWT (15 min) som skickas med varje anrop. Kan inte återkallas,
 *               därför den korta livslängden.
 * Refresh token: långlivad slumpsträng (14 dagar) som bara används för att hämta en ny access token.
 *               Sparas i databasen och KAN återkallas (utloggning, stöld).
 */
@Service
public class TokenService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JwtEncoder jwtEncoder;
    private final JwtProperties properties;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AppUserRepository userRepository;
    private final Clock clock;

    public TokenService(JwtEncoder jwtEncoder,
                        JwtProperties properties,
                        RefreshTokenRepository refreshTokenRepository,
                        AppUserRepository userRepository,
                        Clock clock) {
        this.jwtEncoder = jwtEncoder;
        this.properties = properties;
        this.refreshTokenRepository = refreshTokenRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    public TokenResponse issueTokens(AppUser user) {
        Instant now = Instant.now(clock);
        String accessToken = createAccessToken(user, now);
        String refreshToken = createRefreshToken(user.getId(), now);
        return new TokenResponse(accessToken, refreshToken, "Bearer", properties.accessTokenTtl().toSeconds());
    }

    /**
     * Byter ett giltigt refresh token mot ett helt nytt par tokens. Det gamla blir oanvändbart (rotation).
     *
     * Om någon skickar ett token som REDAN är återkallat betyder det nästan säkert att det har stulits
     * och använts av två parter. Då återkallas alla användarens tokens, så att tjuven loggas ut.
     * noRollbackFor: annars skulle den återkallningen rullas tillbaka när undantaget kastas.
     */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public TokenResponse rotate(String rawRefreshToken) {
        Instant now = Instant.now(clock);
        RefreshToken stored = refreshTokenRepository.findByTokenHash(hash(rawRefreshToken))
                .orElseThrow(InvalidRefreshTokenException::new);

        if (stored.isRevoked()) {
            refreshTokenRepository.revokeAllForUser(stored.getUserId(), now);
            throw new InvalidRefreshTokenException();
        }
        if (stored.isExpired(now)) {
            throw new InvalidRefreshTokenException();
        }

        stored.revoke(now);
        AppUser user = userRepository.findById(stored.getUserId())
                .orElseThrow(InvalidRefreshTokenException::new);
        return issueTokens(user);
    }

    @Transactional
    public void revoke(String rawRefreshToken) {
        refreshTokenRepository.findByTokenHash(hash(rawRefreshToken))
                .ifPresent(token -> token.revoke(Instant.now(clock)));
    }

    private String createAccessToken(AppUser user, Instant now) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTokenTtl()))
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private String createRefreshToken(Long userId, Instant now) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        refreshTokenRepository.save(new RefreshToken(userId, hash(raw), now, now.plus(properties.refreshTokenTtl())));
        return raw;
    }

    /** SHA-256 räcker här: tokenet är 256 bitar slump, så det kan inte gissas (till skillnad från lösenord). */
    static String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
