package se.danzavodnik.jobtracker.savedsearch;

public class SavedSearchLimitReachedException extends RuntimeException {
    public SavedSearchLimitReachedException(int max) {
        super("You can have at most " + max + " saved searches");
    }
}
