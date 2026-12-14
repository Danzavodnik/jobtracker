package se.danzavodnik.jobtracker.savedsearch.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateSavedSearchRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 100)
        String name,

        @NotBlank(message = "Query is required")
        @Size(max = 200)
        String query
) {}
