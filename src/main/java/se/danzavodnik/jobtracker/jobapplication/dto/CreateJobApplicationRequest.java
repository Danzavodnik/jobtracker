package se.danzavodnik.jobtracker.jobapplication.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import se.danzavodnik.jobtracker.jobapplication.ApplicationStatus;

import java.time.LocalDate;

/**
 * @param status      valfri; utelämnad = INTERESTED. Med APPLIED kan man logga ett jobb man redan har sökt.
 * @param appliedAt   valfritt sökdatum; utelämnat = i dag om statusen innebär att jobbet är sökt
 * @param spontaneous true = spontanansökan utan annons
 */
public record CreateJobApplicationRequest(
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

        String notes,

        ApplicationStatus status,

        @PastOrPresent(message = "The application date cannot be in the future")
        LocalDate appliedAt,

        Boolean spontaneous
) {
    /** Utan status, sökdatum och typ – samma som tidigare versioner av API:et. */
    public CreateJobApplicationRequest(String title, String company, String location, String url,
                                       LocalDate deadline, String notes) {
        this(title, company, location, url, deadline, notes, null, null, null);
    }
}
