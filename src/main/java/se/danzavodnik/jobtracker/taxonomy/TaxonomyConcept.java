package se.danzavodnik.jobtracker.taxonomy;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Ett begrepp så som taxonomi-API:et skickar det. Fältnamnen innehåller snedstreck,
 * t.ex. "taxonomy/id", därför behövs @JsonProperty.
 *
 * @param municipalityCode kommunkod med fyra siffror, t.ex. "0380" för Uppsala (bara kommuner)
 * @param regionCode       länskod med två siffror, t.ex. "03" för Uppsala län (bara svenska län)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TaxonomyConcept(
        @JsonProperty("taxonomy/id") String id,
        @JsonProperty("taxonomy/preferred-label") String label,
        @JsonProperty("taxonomy/lau-2-code-2015") String municipalityCode,
        @JsonProperty("taxonomy/national-nuts-level-3-code-2019") String regionCode
) {
    /** Kortare konstruktor för begrepp utan koder, t.ex. "Heltid". */
    public TaxonomyConcept(String id, String label) {
        this(id, label, null, null);
    }
}
