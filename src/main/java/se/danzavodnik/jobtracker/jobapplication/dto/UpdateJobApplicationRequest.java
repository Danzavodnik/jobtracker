package se.danzavodnik.jobtracker.jobapplication.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record UpdateJobApplicationRequest(
        @NotBlank(message = "Title is required")
        @Size(max = 200)
        String title,

        @NotBlank(message = "Company is required")
        @Size(max = 200)
        String company,

        @Size(max = 200)
        String location,

        @Size(max = 1000)
        String url,

        LocalDate deadline,

        String notes
) {}
