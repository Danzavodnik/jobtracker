package se.danzavodnik.jobtracker.platsbanken;

public class PlatsbankenAdNotFoundException extends RuntimeException {
    public PlatsbankenAdNotFoundException(String adId) {
        super("Platsbanken ad " + adId + " not found");
    }
}
