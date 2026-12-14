package se.danzavodnik.jobtracker.savedsearch;

public class SavedSearchNotFoundException extends RuntimeException {
    public SavedSearchNotFoundException(Long id) {
        super("Saved search " + id + " not found");
    }
}
