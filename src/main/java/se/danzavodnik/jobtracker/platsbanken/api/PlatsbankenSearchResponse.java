package se.danzavodnik.jobtracker.platsbanken.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * Svaret från Platsbankens /search-endpoint.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PlatsbankenSearchResponse(
        Total total,
        List<PlatsbankenAd> hits
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Total(int value) {}

    public int totalCount() {
        return total != null ? total.value() : 0;
    }

    public List<PlatsbankenAd> hitsOrEmpty() {
        return hits != null ? hits : List.of();
    }
}
