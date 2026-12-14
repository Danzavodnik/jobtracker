package se.danzavodnik.jobtracker.taxonomy;

import org.junit.jupiter.api.Test;
import se.danzavodnik.jobtracker.auth.MutableClock;
import se.danzavodnik.jobtracker.taxonomy.dto.SearchOptions;
import se.danzavodnik.jobtracker.taxonomy.dto.SearchOptions.Option;
import se.danzavodnik.jobtracker.taxonomy.dto.SearchOptions.RegionOption;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SearchOptionsServiceTest {

    private static final List<TaxonomyConcept> REGIONS = List.of(
            new TaxonomyConcept("zBon_eET_fFU", "Uppsala län", null, "03"),
            new TaxonomyConcept("CifL_Rzy_Mku", "Stockholms län", null, "01"),
            new TaxonomyConcept("CaRE_1nn_cSU", "Skåne län", null, "12"),
            new TaxonomyConcept("zYpL_aGk_QY8", "Midland", null, null));   // utländsk region, ingen länskod

    private static final List<TaxonomyConcept> MUNICIPALITIES = List.of(
            new TaxonomyConcept("otaF_bQY_4ZD", "Uppsala", "0380", null),
            new TaxonomyConcept("Bbs5_JUs_Qh5", "Enköping", "0381", null),
            new TaxonomyConcept("AvNB_uwa_6n6", "Stockholm", "0180", null),
            new TaxonomyConcept("oYPt_yRA_Smm", "Malmö", "1280", null),
            new TaxonomyConcept("xxxx_xxx_xxx", "Trasig", null, null));   // saknar kommunkod

    @Test
    void groupsMunicipalitiesUnderTheirRegion_usingTheFirstTwoDigitsOfTheCode() {
        List<RegionOption> regions = SearchOptionsService.groupMunicipalitiesByRegion(REGIONS, MUNICIPALITIES);

        RegionOption uppsala = regions.stream().filter(r -> r.label().equals("Uppsala län")).findFirst().orElseThrow();
        assertThat(uppsala.municipalities()).extracting(Option::label).containsExactly("Enköping", "Uppsala");
    }

    @Test
    void skipsForeignRegions_andSortsInSwedishOrder() {
        List<RegionOption> regions = SearchOptionsService.groupMunicipalitiesByRegion(REGIONS, MUNICIPALITIES);

        // Svensk sortering: Skåne före Stockholm före Uppsala, och ingen "Midland"
        assertThat(regions).extracting(RegionOption::label)
                .containsExactly("Skåne län", "Stockholms län", "Uppsala län");
    }

    @Test
    void swedishLettersAreSortedLast() {
        List<Option> options = SearchOptionsService.toOptions(List.of(
                new TaxonomyConcept("1", "Örebro"), new TaxonomyConcept("2", "Arboga"), new TaxonomyConcept("3", "Ödeshög"),
                new TaxonomyConcept("4", "Åre"), new TaxonomyConcept("5", "Älmhult"), new TaxonomyConcept("6", "Ystad")));

        assertThat(options).extracting(Option::label)
                .containsExactly("Arboga", "Ystad", "Åre", "Älmhult", "Ödeshög", "Örebro");
    }

    @Test
    void optionsAreCached_untilTheTtlHasPassed() {
        TaxonomyClient client = mock(TaxonomyClient.class);
        when(client.regions()).thenReturn(REGIONS);
        when(client.municipalities()).thenReturn(MUNICIPALITIES);
        when(client.concepts("worktime-extent")).thenReturn(List.of(new TaxonomyConcept("6YE1_gAC_R2G", "Heltid")));
        when(client.concepts("employment-type")).thenReturn(List.of());
        MutableClock clock = new MutableClock(Instant.parse("2026-12-14T10:00:00Z"));
        TaxonomyProperties properties = new TaxonomyProperties("http://unused", Duration.ofSeconds(1),
                Duration.ofSeconds(1), Duration.ofHours(24));
        SearchOptionsService service = new SearchOptionsService(client, properties, clock);

        SearchOptions first = service.getOptions();
        SearchOptions second = service.getOptions();
        clock.advance(Duration.ofHours(25));
        service.getOptions();

        assertThat(second).isSameAs(first);
        assertThat(first.worktimeExtents()).extracting(Option::label).containsExactly("Heltid");
        verify(client, times(2)).regions();   // en gång från start, en gång efter att cachen gått ut
    }
}
