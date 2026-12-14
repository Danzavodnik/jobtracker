package se.danzavodnik.jobtracker.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginAttemptLimiterTest {

    private static final String EMAIL = "anna@example.com";
    private static final String IP = "10.0.0.1";

    private MutableClock clock;
    private LoginAttemptLimiter limiter;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-15T10:00:00Z"));
        limiter = new LoginAttemptLimiter(clock, 5, 20, Duration.ofMinutes(15));
    }

    private void fail(String email, String ip, int times) {
        for (int i = 0; i < times; i++) {
            limiter.recordFailure(email, ip);
        }
    }

    @Test
    void allowsAttempts_belowTheLimit() {
        fail(EMAIL, IP, 4);

        assertThatCode(() -> limiter.checkAllowed(EMAIL, IP)).doesNotThrowAnyException();
    }

    @Test
    void blocks_afterMaxFailuresForSameEmail() {
        fail(EMAIL, IP, 5);

        assertThatThrownBy(() -> limiter.checkAllowed(EMAIL, IP))
                .isInstanceOf(TooManyLoginAttemptsException.class);
    }

    @Test
    void blocksEmail_evenFromAnotherIp() {
        fail(EMAIL, IP, 5);

        assertThatThrownBy(() -> limiter.checkAllowed(EMAIL, "10.0.0.2"))
                .isInstanceOf(TooManyLoginAttemptsException.class);
    }

    @Test
    void otherEmails_areNotAffected() {
        fail(EMAIL, IP, 5);

        assertThatCode(() -> limiter.checkAllowed("bertil@example.com", "10.0.0.2")).doesNotThrowAnyException();
    }

    @Test
    void unblocks_whenTheWindowHasPassed() {
        fail(EMAIL, IP, 5);

        clock.advance(Duration.ofMinutes(15).plusSeconds(1));

        assertThatCode(() -> limiter.checkAllowed(EMAIL, IP)).doesNotThrowAnyException();
    }

    @Test
    void successfulLogin_clearsFailuresForThatEmail() {
        fail(EMAIL, IP, 4);
        limiter.recordSuccess(EMAIL);
        fail(EMAIL, IP, 4);

        assertThatCode(() -> limiter.checkAllowed(EMAIL, IP)).doesNotThrowAnyException();
    }

    @Test
    void blocksIp_thatTriesManyDifferentEmails() {
        // Credential stuffing: en angripare testar en lista med olika konton från samma IP
        for (int i = 0; i < 20; i++) {
            limiter.recordFailure("user" + i + "@example.com", IP);
        }

        assertThatThrownBy(() -> limiter.checkAllowed("new@example.com", IP))
                .isInstanceOf(TooManyLoginAttemptsException.class);
    }
}
