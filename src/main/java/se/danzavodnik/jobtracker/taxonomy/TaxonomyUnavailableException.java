package se.danzavodnik.jobtracker.taxonomy;

public class TaxonomyUnavailableException extends RuntimeException {
    public TaxonomyUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
