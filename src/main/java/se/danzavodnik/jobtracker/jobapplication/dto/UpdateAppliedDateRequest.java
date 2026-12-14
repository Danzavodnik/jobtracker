package se.danzavodnik.jobtracker.jobapplication.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;

import java.time.LocalDate;

public record UpdateAppliedDateRequest(
        @NotNull(message = "Date is required")
        @PastOrPresent(message = "The application date cannot be in the future")
        LocalDate appliedAt
) {}
