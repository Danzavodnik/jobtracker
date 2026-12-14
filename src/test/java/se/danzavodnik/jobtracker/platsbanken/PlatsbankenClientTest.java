package se.danzavodnik.jobtracker.platsbanken;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenSearchResponse;
import se.danzavodnik.jobtracker.platsbanken.search.JobSearchCriteria;
import se.danzavodnik.jobtracker.platsbanken.search.SortOrder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/**
 * Testar klienten utan att anropa det riktiga API:et.
 * MockRestServiceServer fångar HTTP-anropen och svarar med JSON som vi bestämmer.
 */
class PlatsbankenClientTest {

    private static final String BASE_URL = "https://jobsearch.test";

    // Förkortat exempel på hur Platsbankens API faktiskt svarar
    private static final String SEARCH_JSON = """
            {
              "total": {"value": 289},
              "positions": 381,
              "hits": [
                {
                  "relevance": 1.0,
                  "id": "31559335",
                  "headline": "Systemutvecklare Java",
                  "application_deadline": "2026-10-27T23:59:59",
                  "number_of_vacancies": 1,
                  "employer": {"name": "Empir Industry AB", "organization_number": "5590806088"},
                  "workplace_address": {"municipality": "Göteborg", "region": "Västra Götalands län", "city": "Göteborg"},
                  "webpage_url": "https://arbetsformedlingen.se/platsbanken/annonser/31559335",
                  "publication_date": "2026-10-06T12:42:06",
                  "removed": false
                }
              ]
            }
            """;

    private MockRestServiceServer server;
    private PlatsbankenClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        client = new PlatsbankenClient(builder.build());
    }

    @Test
    void search_callsSearchEndpoint_andParsesResponse() {
        server.expect(requestTo(BASE_URL + "/search?q=java&sort=relevance&limit=20&offset=0"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(SEARCH_JSON, MediaType.APPLICATION_JSON));

        PlatsbankenSearchResponse response = client.search(JobSearchCriteria.ofQuery("java"), 20, 0);

        assertThat(response.totalCount()).isEqualTo(289);
        assertThat(response.hitsOrEmpty()).hasSize(1);

        PlatsbankenAd ad = response.hitsOrEmpty().get(0);
        assertThat(ad.id()).isEqualTo("31559335");
        assertThat(ad.headline()).isEqualTo("Systemutvecklare Java");
        assertThat(ad.employerName()).isEqualTo("Empir Industry AB");
        assertThat(ad.location()).isEqualTo("Göteborg");
        assertThat(ad.applicationDeadline()).isEqualTo(LocalDateTime.of(2026, 10, 27, 23, 59, 59));
        assertThat(ad.webpageUrl()).isEqualTo("https://arbetsformedlingen.se/platsbanken/annonser/31559335");

        server.verify();   // kontrollerar att det förväntade anropet faktiskt gjordes
    }

    @Test
    void search_throwsUnavailable_whenPlatsbankenReturnsServerError() {
        server.expect(requestTo(BASE_URL + "/search?q=java&sort=relevance&limit=20&offset=0"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.search(JobSearchCriteria.ofQuery("java"), 20, 0))
                .isInstanceOf(PlatsbankenUnavailableException.class);
    }

    @Test
    void findAd_returnsAd_whenItExists() {
        server.expect(requestTo(BASE_URL + "/ad/31559335"))
                .andRespond(withSuccess("""
                        {"id": "31559335", "headline": "Systemutvecklare Java",
                         "employer": {"name": "Empir Industry AB"}, "removed": false}
                        """, MediaType.APPLICATION_JSON));

        Optional<PlatsbankenAd> ad = client.findAd("31559335");

        assertThat(ad).isPresent();
        assertThat(ad.get().headline()).isEqualTo("Systemutvecklare Java");
    }

    @Test
    void findAd_returnsEmpty_whenPlatsbankenReturns404() {
        server.expect(requestTo(BASE_URL + "/ad/123"))
                .andRespond(withResourceNotFound());

        assertThat(client.findAd("123")).isEmpty();
    }

    @Test
    void findAd_returnsEmpty_whenAdIsRemoved() {
        server.expect(requestTo(BASE_URL + "/ad/123"))
                .andRespond(withSuccess("""
                        {"id": "123", "headline": "Gammal annons", "removed": true}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.findAd("123")).isEmpty();
    }

    // ---------- instegsjobb ----------

    private static final String ENTRY_LEVEL_JSON = """
            {
              "total": {"value": 1},
              "hits": [
                {
                  "id": "777",
                  "headline": "Butiksbiträde",
                  "experience_required": false,
                  "driving_license_required": false,
                  "working_hours_type": {"concept_id": "x", "label": "Heltid"},
                  "scope_of_work": {"min": 80, "max": 100},
                  "employment_type": {"label": "Vanlig anställning"},
                  "occupation": {"label": "Butikssäljare, fackhandel"},
                  "occupation_group": {"label": "Butikspersonal"},
                  "description": {"text": "Vi söker ett glatt butiksbiträde."},
                  "must_have": {"skills": [{"label": "Kassahantering"}]},
                  "nice_to_have": {"skills": [], "work_experiences": [{"label": "Butikssäljare"}]},
                  "workplace_address": {"municipality": "Umeå"}
                }
              ]
            }
            """;

    @Test
    void search_sendsRequirementFilters_andParsesExtraFields() {
        server.expect(requestTo(startsWith(BASE_URL + "/search")))
                .andExpect(queryParam("q", "junior"))
                .andExpect(queryParam("experience", "false"))
                .andExpect(queryParam("driving-license-required", "false"))
                .andExpect(queryParam("sort", "pubdate-desc"))
                .andExpect(queryParam("limit", "100"))
                .andExpect(queryParam("offset", "200"))
                .andRespond(withSuccess(ENTRY_LEVEL_JSON, MediaType.APPLICATION_JSON));

        PlatsbankenSearchResponse response = client.search(new JobSearchCriteria("junior", null, null,
                true, true, null, null, false, false, null, SortOrder.NEWEST), 100, 200);

        PlatsbankenAd ad = response.hitsOrEmpty().get(0);
        assertThat(ad.experienceRequired()).isFalse();
        assertThat(ad.drivingLicenseRequired()).isFalse();
        assertThat(ad.workingHoursLabel()).isEqualTo("Heltid");
        assertThat(ad.scopeMin()).isEqualTo(80);
        assertThat(ad.scopeMax()).isEqualTo(100);
        assertThat(ad.employmentTypeLabel()).isEqualTo("Vanlig anställning");
        assertThat(ad.occupationLabel()).isEqualTo("Butikssäljare, fackhandel");
        assertThat(ad.descriptionText()).contains("butiksbiträde");
        assertThat(ad.requiredSkillLabels()).containsExactly("Kassahantering");
        assertThat(ad.location()).isEqualTo("Umeå");
        server.verify();
    }

    @Test
    void search_withTraineeOnly_addsTraineeFlag_andOmitsEmptyQuery() {
        server.expect(requestTo(BASE_URL + "/search?driving-license-required=false&experience=false"
                        + "&trainee=true&sort=pubdate-desc&limit=100&offset=0"))
                .andRespond(withSuccess("""
                        {"total": {"value": 0}, "hits": []}
                        """, MediaType.APPLICATION_JSON));

        PlatsbankenSearchResponse response = client.search(new JobSearchCriteria(null, null, null,
                true, true, null, null, false, true, null, SortOrder.NEWEST), 100, 0);

        assertThat(response.hitsOrEmpty()).isEmpty();
        server.verify();
    }

    @Test
    void search_sendsLocationAndOtherFilters_asRepeatedParameters() {
        server.expect(requestTo(BASE_URL + "/search?q=lager"
                        + "&municipality=otaF_bQY_4ZD&municipality=AvNB_uwa_6n6"
                        + "&region=zBon_eET_fFU"
                        + "&worktime-extent=6YE1_gAC_R2G"
                        + "&employment-type=PFZr_Syz_cUq"
                        + "&remote=true"
                        + "&published-after=10080"
                        + "&sort=applydate-asc&limit=20&offset=40"))
                .andRespond(withSuccess("""
                        {"total": {"value": 0}, "hits": []}
                        """, MediaType.APPLICATION_JSON));

        client.search(new JobSearchCriteria("lager", List.of("otaF_bQY_4ZD", "AvNB_uwa_6n6"),
                List.of("zBon_eET_fFU"), false, false, List.of("6YE1_gAC_R2G"), List.of("PFZr_Syz_cUq"),
                true, false, 7, SortOrder.DEADLINE), 20, 40);

        server.verify();
    }
}
