package se.danzavodnik.jobtracker.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import se.danzavodnik.jobtracker.auth.dto.RegisterRequest;
import se.danzavodnik.jobtracker.auth.dto.TokenResponse;
import se.danzavodnik.jobtracker.user.AppUser;
import se.danzavodnik.jobtracker.user.AppUserRepository;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String EMAIL = "anna@example.com";
    private static final String IP = "10.0.0.1";

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private TokenService tokenService;

    @Mock
    private LoginAttemptLimiter limiter;

    private AuthService service;

    @BeforeEach
    void setUp() {
        when(passwordEncoder.encode("dummy-password-used-only-for-timing")).thenReturn("DUMMY_HASH");
        service = new AuthService(userRepository, passwordEncoder, tokenService, limiter, true);
    }

    // ---------- register ----------

    @Test
    void register_normalizesEmail_andStoresHashInsteadOfPassword() {
        when(userRepository.existsByEmail(EMAIL)).thenReturn(false);
        when(passwordEncoder.encode("ett-langt-losenord")).thenReturn("HASH");
        when(userRepository.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));

        service.register(new RegisterRequest("  Anna@Example.COM ", "ett-langt-losenord"));

        ArgumentCaptor<AppUser> captor = ArgumentCaptor.forClass(AppUser.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getEmail()).isEqualTo(EMAIL);
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("HASH");
    }

    @Test
    void register_throwsConflict_whenEmailIsTaken() {
        when(userRepository.existsByEmail(EMAIL)).thenReturn(true);

        assertThatThrownBy(() -> service.register(new RegisterRequest(EMAIL, "ett-langt-losenord")))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void register_throwsForbidden_whenRegistrationIsDisabled() {
        AuthService disabled = new AuthService(userRepository, passwordEncoder, tokenService, limiter, false);

        assertThatThrownBy(() -> disabled.register(new RegisterRequest(EMAIL, "ett-langt-losenord")))
                .isInstanceOf(RegistrationDisabledException.class);
        verify(userRepository, never()).save(any());
    }

    // ---------- login ----------

    @Test
    void login_withCorrectPassword_issuesTokens_andClearsFailures() {
        AppUser user = new AppUser(EMAIL, "HASH");
        TokenResponse tokens = new TokenResponse("access", "refresh", "Bearer", 900);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("ratt-losenord", "HASH")).thenReturn(true);
        when(tokenService.issueTokens(user)).thenReturn(tokens);

        TokenResponse result = service.login("Anna@example.com", "ratt-losenord", IP);

        assertThat(result).isEqualTo(tokens);
        verify(limiter).checkAllowed(EMAIL, IP);
        verify(limiter).recordSuccess(EMAIL);
    }

    @Test
    void login_withWrongPassword_recordsFailure_andThrows() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(new AppUser(EMAIL, "HASH")));
        when(passwordEncoder.matches("fel-losenord", "HASH")).thenReturn(false);

        assertThatThrownBy(() -> service.login(EMAIL, "fel-losenord", IP))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(limiter).recordFailure(EMAIL, IP);
        verifyNoInteractions(tokenService);
    }

    @Test
    void login_withUnknownEmail_stillChecksAPassword_andGivesSameError() {
        when(userRepository.findByEmail("okand@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login("okand@example.com", "nagot-losenord", IP))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage(new InvalidCredentialsException().getMessage());

        // Lösenordskontrollen körs mot en dummy-hash, så att svarstiden inte avslöjar att kontot saknas
        verify(passwordEncoder).matches("nagot-losenord", "DUMMY_HASH");
        verify(limiter).recordFailure("okand@example.com", IP);
    }

    @Test
    void login_whenBlocked_doesNotEvenCheckThePassword() {
        doThrow(new TooManyLoginAttemptsException(Duration.ofMinutes(15)))
                .when(limiter).checkAllowed(EMAIL, IP);

        assertThatThrownBy(() -> service.login(EMAIL, "ratt-losenord", IP))
                .isInstanceOf(TooManyLoginAttemptsException.class);

        verify(passwordEncoder, never()).matches(any(), any());
        verifyNoInteractions(userRepository, tokenService);
    }
}
