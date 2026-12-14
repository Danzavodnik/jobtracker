package se.danzavodnik.jobtracker.jobapplication;

public class ApplicationNotAppliedException extends RuntimeException {
    public ApplicationNotAppliedException(Long id) {
        super("Job application " + id + " is not marked as applied, so it has no application date");
    }
}
