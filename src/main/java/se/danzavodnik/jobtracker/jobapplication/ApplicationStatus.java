package se.danzavodnik.jobtracker.jobapplication;

public enum ApplicationStatus {
    INTERESTED,
    APPLIED,
    INTERVIEW,
    OFFER,
    REJECTED;

    /**
     * true för alla steg efter "intresserad" – då har ansökan skickats.
     * Även ett avslag betyder att man har sökt jobbet.
     */
    public boolean meansApplied() {
        return this != INTERESTED;
    }
}
