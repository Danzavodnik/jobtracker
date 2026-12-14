package se.danzavodnik.jobtracker.taxonomy;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;

/**
 * Hämtar begrepp från Arbetsförmedlingens taxonomi: län, kommuner, omfattning och anställningsformer.
 * Det är samma id:n som Platsbankens sök-API använder i sina filter.
 */
@Component
public class TaxonomyClient {

    private static final ParameterizedTypeReference<List<TaxonomyConcept>> CONCEPT_LIST =
            new ParameterizedTypeReference<>() {};

    private final RestClient restClient;

    public TaxonomyClient(RestClient taxonomyRestClient) {
        this.restClient = taxonomyRestClient;
    }

    /** Alla regioner, även utländska. Svenska län känns igen på att de har en länskod. */
    public List<TaxonomyConcept> regions() {
        return get("/v1/taxonomy/specific/concepts/region");
    }

    /** Sveriges kommuner, med kommunkod. */
    public List<TaxonomyConcept> municipalities() {
        return get("/v1/taxonomy/specific/concepts/municipality");
    }

    /** T.ex. "worktime-extent" (Heltid/Deltid) eller "employment-type" (Vanlig anställning m.fl.). */
    public List<TaxonomyConcept> concepts(String type) {
        try {
            List<TaxonomyConcept> concepts = restClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/v1/taxonomy/main/concepts").queryParam("type", type).build())
                    .retrieve()
                    .body(CONCEPT_LIST);
            return concepts != null ? concepts : List.of();
        } catch (RestClientException e) {
            throw new TaxonomyUnavailableException("Fetching " + type + " from the taxonomy failed", e);
        }
    }

    private List<TaxonomyConcept> get(String path) {
        try {
            List<TaxonomyConcept> concepts = restClient.get().uri(path).retrieve().body(CONCEPT_LIST);
            return concepts != null ? concepts : List.of();
        } catch (RestClientException e) {
            throw new TaxonomyUnavailableException("Fetching " + path + " from the taxonomy failed", e);
        }
    }
}
