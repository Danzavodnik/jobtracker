package se.danzavodnik.jobtracker.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import se.danzavodnik.jobtracker.auth.dto.RegisterRequest;
import se.danzavodnik.jobtracker.auth.dto.TokenResponse;
import se.danzavodnik.jobtracker.user.AppUser;
import se.danzavodnik.jobtracker.user.AppUserRepository;

import java.util.Locale;
import java.util.Optional;

/**
 * Ingen @Transactional här: Argon2 tar medvetet lång tid, och då ska ingen databasanslutning hållas upptagen.
 */
@Service
public class AuthService {

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final LoginAttemptLimiter attemptLimiter;
    private final boolean registrationEnabled;

    /** Används för att jämföra mot när e-posten inte finns, så att svarstiden blir densamma. */
    private final String dummyPasswordHash;

    public AuthService(AppUserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       TokenService tokenService,
                       LoginAttemptLimiter attemptLimiter,
                       @Value("${jobtracker.registration.enabled:true}") boolean registrationEnabled) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.attemptLimiter = attemptLimiter;
        this.registrationEnabled = registrationEnabled;
        this.dummyPasswordHash = passwordEncoder.encode("dummy-password-used-only-for-timing");
    }

    public AppUser register(RegisterRequest request) {
        if (!registrationEnabled) {
            throw new RegistrationDisabledException();
        }
        String email = normalize(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException();
        }
        return userRepository.save(new AppUser(email, passwordEncoder.encode(request.password())));
    }

    public TokenResponse login(String rawEmail, String password, String ipAddress) {
        String email = normalize(rawEmail);
        attemptLimiter.checkAllowed(email, ipAddress);

        Optional<AppUser> user = userRepository.findByEmail(email);

        // Lösenordet kontrolleras ALLTID, även om e-posten inte finns. Annars svarar servern
        // märkbart snabbare för okända adresser, och då kan man ta reda på vilka konton som finns.
        String hashToCheck = user.map(AppUser::getPasswordHash).orElse(dummyPasswordHash);
        boolean passwordMatches = passwordEncoder.matches(password, hashToCheck);

        if (user.isEmpty() || !passwordMatches) {
            attemptLimiter.recordFailure(email, ipAddress);
            throw new InvalidCredentialsException();   // samma fel oavsett vad som var fel
        }

        attemptLimiter.recordSuccess(email);
        return tokenService.issueTokens(user.get());
    }

    public TokenResponse refresh(String refreshToken) {
        return tokenService.rotate(refreshToken);
    }

    public void logout(String refreshToken) {
        tokenService.revoke(refreshToken);
    }

    static String normalize(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
