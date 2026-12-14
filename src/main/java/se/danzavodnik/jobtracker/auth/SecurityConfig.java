package se.danzavodnik.jobtracker.auth;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.security.SecureRandom;
import java.util.Base64;

@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(JwtProperties.class)
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);
    private static final int MIN_KEY_BYTES = 32;   // 256 bitar, krav för HS256

    /**
     * Reglerna för vilka anrop som kräver inloggning.
     */
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // CSRF-skydd behövs för cookie-baserad inloggning. Vi skickar token i en header,
                // och den skickar webbläsaren aldrig automatiskt – därför kan det stängas av.
                .csrf(csrf -> csrf.disable())
                // Inga sessioner på servern: varje anrop bär sin egen token
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/**", "/error").permitAll()
                        // Hälsokontroll för driftmiljön och API-dokumentationen är öppna.
                        // Själva API-anropen i dokumentationen kräver fortfarande en token.
                        .requestMatchers("/actuator/health", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        // Webbgränssnittet (HTML, CSS, JavaScript). Datan hämtas via API:et, som kräver inloggning.
                        .requestMatchers("/", "/index.html", "/assets/**", "/favicon.ico").permitAll()
                        .anyRequest().authenticated())
                // Läs "Authorization: Bearer <token>" och validera JWT:n
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()));

        return http.build();
    }

    /**
     * Argon2id med OWASP:s rekommenderade minimivärden:
     * 19 MiB minne, 2 iterationer, parallellitet 1.
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        int saltLength = 16;
        int hashLength = 32;
        int parallelism = 1;
        int memoryKiB = 19 * 1024;
        int iterations = 2;
        return new Argon2PasswordEncoder(saltLength, hashLength, parallelism, memoryKiB, iterations);
    }

    @Bean
    SecretKey jwtSigningKey(JwtProperties properties,
                            @Value("${jobtracker.jwt.require-secret:false}") boolean requireSecret) {
        String secret = properties.secret();
        if (secret == null || secret.isBlank()) {
            if (requireSecret) {
                throw new IllegalStateException("JWT_SECRET must be set when jobtracker.jwt.require-secret=true");
            }
            log.warn("JWT_SECRET is not set - using a random key. Tokens will stop working after restart. "
                    + "Never run like this in production.");
            byte[] randomKey = new byte[MIN_KEY_BYTES];
            new SecureRandom().nextBytes(randomKey);
            return new SecretKeySpec(randomKey, "HmacSHA256");
        }

        byte[] keyBytes = Base64.getDecoder().decode(secret);
        if (keyBytes.length < MIN_KEY_BYTES) {
            throw new IllegalStateException("JWT_SECRET must be at least 256 bits (32 bytes), base64-encoded");
        }
        return new SecretKeySpec(keyBytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtSigningKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(jwtSigningKey));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtSigningKey, JwtProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSigningKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        // Kontrollerar signatur, utgångstid OCH att tokenet är utfärdat av just den här appen
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.issuer()));
        return decoder;
    }
}
