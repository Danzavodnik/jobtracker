package se.danzavodnik.jobtracker;

import org.springframework.test.web.servlet.request.RequestPostProcessor;
import se.danzavodnik.jobtracker.user.AppUser;
import se.danzavodnik.jobtracker.user.AppUserRepository;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/**
 * Hjälpmetoder för tester som behöver en inloggad användare.
 */
public final class TestAuth {

    private TestAuth() {
    }

    /**
     * Gör anropet som om användaren med detta id vore inloggad.
     * Spring Security-test skapar en färdig JWT-autentisering, så vi slipper logga in på riktigt i varje test.
     */
    public static RequestPostProcessor asUser(Long userId) {
        return jwt().jwt(token -> token.subject(String.valueOf(userId)));
    }

    /** Skapar en användare i databasen. Lösenordet spelar ingen roll i tester som använder asUser(). */
    public static AppUser createUser(AppUserRepository repository, String email) {
        return repository.save(new AppUser(email, "not-a-real-hash"));
    }
}
