package se.danzavodnik.jobtracker.report;

public class InvalidActivityReportException extends RuntimeException {
    public InvalidActivityReportException(String message) {
        super(message);
    }
}
