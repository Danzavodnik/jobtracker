package se.danzavodnik.jobtracker.taxonomy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class TaxonomyClientTest {

    private static final String BASE_URL = "https://taxonomy.example";

    private MockRestServiceServer server;
    private TaxonomyClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        client = new TaxonomyClient(builder.build());
    }

    @Test
    void municipalities_parsesFieldNamesWithSlashes() {
        server.expect(requestTo(BASE_URL + "/v1/taxonomy/specific/concepts/municipality"))
                .andRespond(withSuccess("""
                        [{"taxonomy/lau-2-code-2015": "0380", "taxonomy/type": "municipality",
                          "taxonomy/definition": "Uppsala", "taxonomy/id": "otaF_bQY_4ZD",
                          "taxonomy/preferred-label": "Uppsala"}]
                        """, MediaType.APPLICATION_JSON));

        List<TaxonomyConcept> municipalities = client.municipalities();

        assertThat(municipalities).containsExactly(new TaxonomyConcept("otaF_bQY_4ZD", "Uppsala", "0380", null));
        server.verify();
    }

    @Test
    void regions_readsTheNationalRegionCode() {
        server.expect(requestTo(BASE_URL + "/v1/taxonomy/specific/concepts/region"))
                .andRespond(withSuccess("""
                        [{"taxonomy/national-nuts-level-3-code-2019": "03", "taxonomy/id": "zBon_eET_fFU",
                          "taxonomy/preferred-label": "Uppsala län"},
                         {"taxonomy/id": "zYpL_aGk_QY8", "taxonomy/preferred-label": "Midland"}]
                        """, MediaType.APPLICATION_JSON));

        List<TaxonomyConcept> regions = client.regions();

        assertThat(regions.get(0).regionCode()).isEqualTo("03");
        assertThat(regions.get(1).regionCode()).isNull();
    }

    @Test
    void concepts_sendsTheTypeAsParameter() {
        server.expect(requestTo(BASE_URL + "/v1/taxonomy/main/concepts?type=worktime-extent"))
                .andRespond(withSuccess("""
                        [{"taxonomy/id": "6YE1_gAC_R2G", "taxonomy/preferred-label": "Heltid"}]
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.concepts("worktime-extent")).extracting(TaxonomyConcept::label).containsExactly("Heltid");
    }

    @Test
    void throwsUnavailable_whenTheTaxonomyIsDown() {
        server.expect(requestTo(BASE_URL + "/v1/taxonomy/specific/concepts/region")).andRespond(withServerError());

        assertThatThrownBy(() -> client.regions()).isInstanceOf(TaxonomyUnavailableException.class);
    }
}
