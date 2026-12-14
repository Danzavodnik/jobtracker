package se.danzavodnik.jobtracker.jobapplication.dto;

import se.danzavodnik.jobtracker.jobapplication.ApplicationSource;
import se.danzavodnik.jobtracker.jobapplication.ApplicationStatus;
import se.danzavodnik.jobtracker.jobapplication.JobApplication;

import java.time.Instant;
import java.time.LocalDate;

public record JobApplicationResponse(
        Long id,
        String title,
        String company,
        String location,
        String url,
        ApplicationStatus status,
        ApplicationSource source,
        LocalDate deadline,
        LocalDate appliedAt,
        String notes,
        Instant createdAt,
        Instant updatedAt
) {
    public static JobApplicationResponse from(JobApplication application) {
        return new JobApplicationResponse(
                application.getId(),
                application.getTitle(),
                application.getCompany(),
                application.getLocation(),
                application.getUrl(),
                application.getStatus(),
                application.getSource(),
                application.getDeadline(),
                application.getAppliedAt(),
                application.getNotes(),
                application.getCreatedAt(),
                application.getUpdatedAt()
        );
    }
}
