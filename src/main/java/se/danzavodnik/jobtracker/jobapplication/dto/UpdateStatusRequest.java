package se.danzavodnik.jobtracker.jobapplication.dto;

import jakarta.validation.constraints.NotNull;
import se.danzavodnik.jobtracker.jobapplication.ApplicationStatus;

public record UpdateStatusRequest(
        @NotNull(message = "Status is required")
        ApplicationStatus status
) {}
