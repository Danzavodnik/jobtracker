package se.danzavodnik.jobtracker.platsbanken;

public class AdAlreadyImportedException extends RuntimeException {
    public AdAlreadyImportedException(String adId) {
        super("Platsbanken ad " + adId + " has already been imported");
    }
}
