package se.danzavodnik.jobtracker.auth;

public class RegistrationDisabledException extends RuntimeException {
    public RegistrationDisabledException() {
        super("Registration of new accounts is disabled");
    }
}
