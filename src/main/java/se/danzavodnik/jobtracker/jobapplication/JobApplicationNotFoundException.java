package se.danzavodnik.jobtracker.jobapplication;

public class JobApplicationNotFoundException extends RuntimeException {
    public JobApplicationNotFoundException(Long id) {
        super("Job application " + id + " not found");
    }
}
