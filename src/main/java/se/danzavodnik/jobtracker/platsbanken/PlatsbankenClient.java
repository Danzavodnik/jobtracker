package se.danzavodnik.jobtracker.platsbanken;

import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenSearchResponse;
import se.danzavodnik.jobtracker.platsbanken.search.JobSearchCriteria;

import java.util.Optional;

/**
 * Den enda klassen som pratar HTTP med Platsbanken.
 * Resten av appen behöver inte veta något om URL:er, statuskoder eller JSON-format.
 */
@Component
public class PlatsbankenClient {

    private static final int MINUTES_PER_DAY = 24 * 60;

    private final RestClient restClient;

    public PlatsbankenClient(RestClient platsbankenRestClient) {
        this.restClient = platsbankenRestClient;
    }

    /**
     * Söker i Platsbanken med alla filter i criteria. Varje lista skickas som upprepade parametrar,
     * t.ex. municipality=A&municipality=B, vilket Platsbanken tolkar som "A eller B".
     */
    public PlatsbankenSearchResponse search(JobSearchCriteria criteria, int limit, int offset) {
        try {
            PlatsbankenSearchResponse response = restClient.get()
                    .uri(uriBuilder -> {
                        uriBuilder.path("/search");
                        if (criteria.query() != null) {
                            uriBuilder.queryParam("q", criteria.query());
                        }
                        criteria.municipalities().forEach(id -> uriBuilder.queryParam("municipality", id));
                        criteria.regions().forEach(id -> uriBuilder.queryParam("region", id));
                        criteria.worktimeExtents().forEach(id -> uriBuilder.queryParam("worktime-extent", id));
                        criteria.employmentTypes().forEach(id -> uriBuilder.queryParam("employment-type", id));
                        if (criteria.noDrivingLicense()) {
                            uriBuilder.queryParam("driving-license-required", false);
                        }
                        if (criteria.noExperience()) {
                            uriBuilder.queryParam("experience", false);
                        }
                        if (criteria.remoteOnly()) {
                            uriBuilder.queryParam("remote", true);
                        }
                        if (criteria.traineeOnly()) {
                            uriBuilder.queryParam("trainee", true);
                        }
                        if (criteria.publishedWithinDays() != null) {
                            // Platsbanken tar emot antal minuter bakåt i tiden
                            uriBuilder.queryParam("published-after", criteria.publishedWithinDays() * MINUTES_PER_DAY);
                        }
                        return uriBuilder
                                .queryParam("sort", criteria.sort().apiValue())
                                .queryParam("limit", limit)
                                .queryParam("offset", offset)
                                .build();
                    })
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
