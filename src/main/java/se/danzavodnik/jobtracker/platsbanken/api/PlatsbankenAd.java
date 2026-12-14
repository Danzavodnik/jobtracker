package se.danzavodnik.jobtracker.platsbanken.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

/**
 * En annons så som Platsbankens API skickar den.
 * Vi tar bara med de fält vi behöver – resten ignoreras.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PlatsbankenAd(
        String id,
        String headline,
        Employer employer,
        @JsonProperty("workplace_address") WorkplaceAddress workplaceAddress,
        @JsonProperty("application_deadline") LocalDateTime applicationDeadline,
        @JsonProperty("webpage_url") String webpageUrl,
        @JsonProperty("publication_date") LocalDateTime publicationDate,
        Boolean removed
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Employer(String name) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record WorkplaceAddress(String municipality, String city, String region) {}

    public String employerName() {
        return employer != null ? employer.name() : null;
    }

    public String location() {
        if (workplaceAddress == null) {
            return null;
        }
        return workplaceAddress.municipality() != null
                ? workplaceAddress.municipality()
                : workplaceAddress.city();
    }
}
