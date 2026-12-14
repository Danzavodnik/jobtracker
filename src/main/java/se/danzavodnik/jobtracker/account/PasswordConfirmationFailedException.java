package se.danzavodnik.jobtracker.account;

public class PasswordConfirmationFailedException extends RuntimeException {
    public PasswordConfirmationFailedException() {
        super("Password confirmation failed");
    }
}
