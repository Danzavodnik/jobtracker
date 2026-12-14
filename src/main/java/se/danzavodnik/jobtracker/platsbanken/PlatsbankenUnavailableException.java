package se.danzavodnik.jobtracker.platsbanken;

/**
 * Platsbanken svarade inte, svarade med ett serverfel eller skickade något vi inte kunde läsa.
 */
public class PlatsbankenUnavailableException extends RuntimeException {
    public PlatsbankenUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
