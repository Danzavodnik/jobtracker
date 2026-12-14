package se.danzavodnik.jobtracker.platsbanken.entrylevel;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.danzavodnik.jobtracker.jobapplication.ApplicationSource;
import se.danzavodnik.jobtracker.jobapplication.JobApplication;
import se.danzavodnik.jobtracker.jobapplication.JobApplicationRepository;
import se.danzavodnik.jobtracker.platsbanken.PlatsbankenClient;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenSearchResponse;
import se.danzavodnik.jobtracker.platsbanken.entrylevel.dto.EntryLevelAdResponse;
import se.danzavodnik.jobtracker.platsbanken.entrylevel.dto.EntryLevelSearchResult;
import se.danzavodnik.jobtracker.platsbanken.search.SortOrder;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EntryLevelJobServiceTest {

    private static final Long OWNER = 1L;

    @Mock
    private PlatsbankenClient client;

    @Mock
    private JobApplicationRepository applicationRepository;

    private EntryLevelJobService service;

    @BeforeEach
    void setUp() {
        // Det riktiga filtret – det är kombinationen av hämtning och filtrering vi vill testa
        service = new EntryLevelJobService(client, new EntryLevelFilter(), applicationRepository);
    }

    private PlatsbankenAd goodAd(String id) {
        return new PlatsbankenAd(id, "Butiksbiträde " + id, new PlatsbankenAd.Employer("Acme AB"),
                new PlatsbankenAd.WorkplaceAddress("Umeå", null, null), null, null, null, false);
    }

    private PlatsbankenAd adWithoutLocation(String id) {
        return new PlatsbankenAd(id, "Jobb " + id, null, null, null, null, null, false);
    }

    private PlatsbankenAd telemarketingAd(String id) {
        return new PlatsbankenAd(id, "Telefonförsäljare sökes", null,
                new PlatsbankenAd.WorkplaceAddress("Umeå", null, null), null, null, null, false);
    }

    private PlatsbankenSearchResponse page(List<PlatsbankenAd> ads) {
        return new PlatsbankenSearchResponse(new PlatsbankenSearchResponse.Total(ads.size()), ads);
    }

    private List<PlatsbankenAd> fullPage(String prefix, java.util.function.Function<String, PlatsbankenAd> factory) {
        return IntStream.range(0, EntryLevelJobService.PAGE_SIZE)
                .mapToObj(i -> factory.apply(prefix + i))
                .toList();
    }

    @Test
    void passesProfileToPlatsbanken_andCountsExclusions() {
        List<PlatsbankenAd> ads = List.of(goodAd("1"), adWithoutLocation("2"), telemarketingAd("3"), goodAd("4"));
        when(client.search(argThat(c -> c != null && "junior".equals(c.query()) && !c.traineeOnly()
                && c.noExperience() && c.noDrivingLicense() && c.sort() == SortOrder.NEWEST), eq(100), eq(0))).thenReturn(page(ads));

        EntryLevelSearchResult result = service.search(OWNER, JobProfile.JUNIOR, 20);

        assertThat(result.ads()).extracting(EntryLevelAdResponse::id).containsExactly("1", "4");
        assertThat(result.scanned()).isEqualTo(4);
        assertThat(result.excluded())
                .containsEntry(ExclusionReason.MISSING_LOCATION, 1)
                .containsEntry(ExclusionReason.TELEMARKETING, 1);
    }

    @Test
    void fetchesMorePages_whenTheFilterRemovesTooMany() {
        when(client.search(argThat(c -> c != null && c.query() == null && c.traineeOnly()), eq(100), eq(0)))
                .thenReturn(page(fullPage("bad", this::adWithoutLocation)));
        when(client.search(argThat(c -> c != null && c.query() == null && c.traineeOnly()), eq(100), eq(100)))
                .thenReturn(page(List.of(goodAd("good1"), goodAd("good2"))));

        EntryLevelSearchResult result = service.search(OWNER, JobProfile.TRAINEE, 20);

        assertThat(result.ads()).hasSize(2);
        assertThat(result.scanned()).isEqualTo(102);
        verify(client, times(2)).search(any(), anyInt(), anyInt());
    }

    @Test
    void neverFetchesMoreThanMaxPages() {
        when(client.search(any(), anyInt(), anyInt()))
                .thenAnswer(inv -> page(fullPage("p" + inv.getArgument(3), this::adWithoutLocation)));

        EntryLevelSearchResult result = service.search(OWNER, JobProfile.ALL, 20);

        assertThat(result.ads()).isEmpty();
        verify(client, times(EntryLevelJobService.MAX_PAGES)).search(any(), anyInt(), anyInt());
    }

    @Test
    void stopsAsSoonAsTheLimitIsReached() {
        when(client.search(any(), eq(100), eq(0)))
                .thenReturn(page(fullPage("ok", this::goodAd)));

        EntryLevelSearchResult result = service.search(OWNER, JobProfile.ALL, 5);

        assertThat(result.ads()).hasSize(5);
        verify(client, times(1)).search(any(), anyInt(), anyInt());
    }

    @Test
    void marksAdsTheUserHasAlreadyImported() {
        when(client.search(any(), anyInt(), eq(0)))
                .thenReturn(page(List.of(goodAd("1"), goodAd("2"))));
        JobApplication imported = new JobApplication(OWNER, "Butiksbiträde", "Acme AB", ApplicationSource.PLATSBANKEN);
        imported.setExternalId("2");
        when(applicationRepository.findByOwnerIdAndExternalIdIn(OWNER, List.of("1", "2"))).thenReturn(List.of(imported));

        EntryLevelSearchResult result = service.search(OWNER, JobProfile.ALL, 20);

        assertThat(result.ads()).extracting(EntryLevelAdResponse::alreadyImported).containsExactly(false, true);
    }

    @Test
    void skipsDuplicateAdsAcrossPages() {
        List<PlatsbankenAd> firstPage = new ArrayList<>(fullPage("x", this::adWithoutLocation));
        firstPage.set(0, goodAd("dup"));
        when(client.search(any(), anyInt(), eq(0))).thenReturn(page(firstPage));
        when(client.search(any(), anyInt(), eq(100))).thenReturn(page(List.of(goodAd("dup"))));

        EntryLevelSearchResult result = service.search(OWNER, JobProfile.ALL, 20);

        assertThat(result.ads()).extracting(EntryLevelAdResponse::id).containsExactly("dup");
    }

    @Test
    void search_passesLocationFiltersToPlatsbanken() {
        when(client.search(any(), anyInt(), anyInt())).thenReturn(page(List.of()));

        service.search(OWNER, JobProfile.RETAIL, List.of("otaF_bQY_4ZD"), List.of("zBon_eET_fFU"), 20);

        verify(client).search(argThat(c -> c != null && c.municipalities().equals(List.of("otaF_bQY_4ZD"))
                && c.regions().equals(List.of("zBon_eET_fFU"))), eq(100), eq(0));
    }
}
