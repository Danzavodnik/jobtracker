package se.danzavodnik.jobtracker.auth;

import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Plockar ut den inloggade användarens id ur JWT:n.
 * Id:t ligger i tokenets "sub"-fält (subject), som vi själva satte när tokenet skapades.
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static Long id(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
