package se.danzavodnik.jobtracker.auth;

import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecurityConfigTest {

    private final SecurityConfig config = new SecurityConfig();

    private JwtProperties withSecret(String secret) {
        return new JwtProperties(secret, "jobtracker", Duration.ofMinutes(15), Duration.ofDays(14));
    }

    @Test
    void missingSecret_failsStartup_whenSecretIsRequired() {
        assertThatThrownBy(() -> config.jwtSigningKey(withSecret(""), true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void missingSecret_givesRandomKey_inDevelopment() {
        SecretKey first = config.jwtSigningKey(withSecret(""), false);
        SecretKey second = config.jwtSigningKey(withSecret(""), false);

        assertThat(first.getEncoded()).hasSize(32);
        assertThat(first.getEncoded()).isNotEqualTo(second.getEncoded());
    }

    @Test
    void tooShortSecret_isRejected() {
        String sixteenBytes = Base64.getEncoder().encodeToString(new byte[16]);

        assertThatThrownBy(() -> config.jwtSigningKey(withSecret(sixteenBytes), true))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void validSecret_isUsed() {
        byte[] keyBytes = new byte[32];
        keyBytes[0] = 42;
        String secret = Base64.getEncoder().encodeToString(keyBytes);

        SecretKey key = config.jwtSigningKey(withSecret(secret), true);

        assertThat(key.getEncoded()).isEqualTo(keyBytes);
        assertThat(key.getAlgorithm()).isEqualTo("HmacSHA256");
    }
}
