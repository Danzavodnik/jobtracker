package se.danzavodnik.jobtracker.platsbanken;

import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenSearchResponse;

import java.util.Optional;

/**
 * Den enda klassen som pratar HTTP med Platsbanken.
 * Resten av appen behöver inte veta något om URL:er, statuskoder eller JSON-format.
 */
@Component
public class PlatsbankenClient {

    private final RestClient restClient;

    public PlatsbankenClient(RestClient platsbankenRestClient) {
        this.restClient = platsbankenRestClient;
    }

    public PlatsbankenSearchResponse search(String query, int limit, int offset) {
        try {
            PlatsbankenSearchResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/search")
                            .queryParam("q", query)
                            .queryParam("limit", limit)
                            .queryParam("offset", offset)
                            .build())
                    .retrieve()
                    .body(PlatsbankenSearchResponse.class);

            return response != null ? response : new PlatsbankenSearchResponse(null, null);
        } catch (RestClientException e) {
            throw new PlatsbankenUnavailableException("Search in Platsbanken failed", e);
        }
    }

    public Optional<PlatsbankenAd> findAd(String adId) {
        try {
            PlatsbankenAd ad = restClient.get()
                    .uri("/ad/{id}", adId)
                    .retrieve()
                    .body(PlatsbankenAd.class);

            if (ad == null || Boolean.TRUE.equals(ad.removed())) {
                return Optional.empty();
            }
            return Optional.of(ad);
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            throw new PlatsbankenUnavailableException("Fetching ad " + adId + " from Platsbanken failed", e);
        }
    }
}
