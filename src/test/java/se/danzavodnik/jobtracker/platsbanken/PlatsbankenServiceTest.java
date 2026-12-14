package se.danzavodnik.jobtracker.platsbanken;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import se.danzavodnik.jobtracker.jobapplication.ApplicationSource;
import se.danzavodnik.jobtracker.jobapplication.ApplicationStatus;
import se.danzavodnik.jobtracker.jobapplication.JobApplication;
import se.danzavodnik.jobtracker.jobapplication.JobApplicationRepository;
import se.danzavodnik.jobtracker.matching.SkillMatcher;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenSearchResponse;
import se.danzavodnik.jobtracker.platsbanken.dto.PlatsbankenAdResponse;
import se.danzavodnik.jobtracker.platsbanken.dto.PlatsbankenSearchResult;
import se.danzavodnik.jobtracker.platsbanken.search.JobSearchCriteria;
import se.danzavodnik.jobtracker.platsbanken.search.SortOrder;
import se.danzavodnik.jobtracker.skill.SkillService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PlatsbankenServiceTest {

    private static final Long OWNER = 1L;
    private static final JobSearchCriteria MATCH_SORTED = JobSearchCriteria.ofQuery("utvecklare").withSort(SortOrder.MATCH);

    @Mock
    private PlatsbankenClient client;

    @Mock
    private JobApplicationRepository repository;

    @Mock
    private SkillService skillService;   // returnerar en tom lista om inget annat anges

    @Spy
    private SkillMatcher skillMatcher = new SkillMatcher();   // den riktiga matchningen, inte en mock

    @InjectMocks
    private PlatsbankenService service;

    private PlatsbankenAd ad(String id, String headline) {
        return new PlatsbankenAd(
                id,
                headline,
                new PlatsbankenAd.Employer("Acme AB"),
                new PlatsbankenAd.WorkplaceAddress("Stockholm", "Stockholm", "Stockholms län"),
                LocalDateTime.of(2026, 12, 31, 23, 59, 59),
                "https://arbetsformedlingen.se/platsbanken/annonser/" + id,
                LocalDateTime.of(2026, 12, 1, 10, 0),
                false);
    }

    // ---------- search ----------

    @Test
    void search_marksAdsThatAreAlreadyImported() {
        when(client.search(JobSearchCriteria.ofQuery("java"), 20, 0)).thenReturn(new PlatsbankenSearchResponse(
                new PlatsbankenSearchResponse.Total(2),
                List.of(ad("111", "Javautvecklare"), ad("222", "Backendutvecklare"))));

        JobApplication alreadyImported = new JobApplication(OWNER, "Javautvecklare", "Acme AB", ApplicationSource.PLATSBANKEN);
        alreadyImported.setExternalId("111");
        when(repository.findByOwnerIdAndExternalIdIn(OWNER, List.of("111", "222"))).thenReturn(List.of(alreadyImported));

        PlatsbankenSearchResult result = service.search(OWNER, JobSearchCriteria.ofQuery("java"), 20, 0);

        assertThat(result.total()).isEqualTo(2);
        assertThat(result.ads()).hasSize(2);
        assertThat(result.ads().get(0).alreadyImported()).isTrue();
        assertThat(result.ads().get(1).alreadyImported()).isFalse();
        assertThat(result.ads().get(0).deadline()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(result.ads().get(0).matchScore()).isNull();   // inga färdigheter angivna
    }

    @Test
    void search_handlesEmptyResponse() {
        when(client.search(JobSearchCriteria.ofQuery("ingenting"), 20, 0)).thenReturn(new PlatsbankenSearchResponse(null, null));
        when(repository.findByOwnerIdAndExternalIdIn(OWNER, List.of())).thenReturn(List.of());

        PlatsbankenSearchResult result = service.search(OWNER, JobSearchCriteria.ofQuery("ingenting"), 20, 0);

        assertThat(result.total()).isZero();
        assertThat(result.ads()).isEmpty();
    }

    // ---------- importAd ----------

    @Test
    void importAd_mapsAdToJobApplication() {
        when(repository.existsByOwnerIdAndExternalId(OWNER, "111")).thenReturn(false);
        when(client.findAd("111")).thenReturn(Optional.of(ad("111", "Javautvecklare")));
        when(repository.save(any(JobApplication.class))).thenAnswer(inv -> inv.getArgument(0));

        JobApplication result = service.importAd(OWNER, "111");

        assertThat(result.getTitle()).isEqualTo("Javautvecklare");
        assertThat(result.getCompany()).isEqualTo("Acme AB");
        assertThat(result.getLocation()).isEqualTo("Stockholm");
        assertThat(result.getDeadline()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(result.getUrl()).endsWith("/111");
        assertThat(result.getExternalId()).isEqualTo("111");
        assertThat(result.getSource()).isEqualTo(ApplicationSource.PLATSBANKEN);
        assertThat(result.getStatus()).isEqualTo(ApplicationStatus.INTERESTED);
        assertThat(result.getOwnerId()).isEqualTo(OWNER);
    }

    @Test
    void importAd_usesFallback_whenEmployerIsMissing() {
        PlatsbankenAd withoutEmployer = new PlatsbankenAd("333", "Utvecklare", null, null, null, null, null, false);
        when(repository.existsByOwnerIdAndExternalId(OWNER, "333")).thenReturn(false);
        when(client.findAd("333")).thenReturn(Optional.of(withoutEmployer));
        when(repository.save(any(JobApplication.class))).thenAnswer(inv -> inv.getArgument(0));

        JobApplication result = service.importAd(OWNER, "333");

        assertThat(result.getCompany()).isEqualTo(PlatsbankenService.UNKNOWN_EMPLOYER);
        assertThat(result.getDeadline()).isNull();
        assertThat(result.getLocation()).isNull();
    }

    @Test
    void importAd_throwsConflict_andSkipsHttpCall_whenAlreadyImported() {
        when(repository.existsByOwnerIdAndExternalId(OWNER, "111")).thenReturn(true);

        assertThatThrownBy(() -> service.importAd(OWNER, "111"))
                .isInstanceOf(AdAlreadyImportedException.class);

        verify(client, never()).findAd(anyString());
        verify(repository, never()).save(any());
    }

    @Test
    void importAd_throwsNotFound_whenAdDoesNotExist() {
        when(repository.existsByOwnerIdAndExternalId(OWNER, "999")).thenReturn(false);
        when(client.findAd("999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.importAd(OWNER, "999"))
                .isInstanceOf(PlatsbankenAdNotFoundException.class);

        verify(repository, never()).save(any());
    }

    // ---------- matchning ----------

    private PlatsbankenAd adWithText(String id, String headline, String description) {
        return new PlatsbankenAd(id, headline, new PlatsbankenAd.Employer("Acme AB"),
                new PlatsbankenAd.WorkplaceAddress("Stockholm", null, null), null, null, null, false,
                new PlatsbankenAd.Description(description), null, null, null, null, null, null, null, null, null);
    }

    @Test
    void search_addsMatchScore_andCanSortByIt() {
        when(skillService.getSkills(OWNER)).thenReturn(List.of("Java", "SQL"));
        when(client.search(MATCH_SORTED, 20, 0)).thenReturn(new PlatsbankenSearchResponse(
                new PlatsbankenSearchResponse.Total(2),
                List.of(adWithText("1", "Frontendutvecklare", "React och CSS"),
                        adWithText("2", "Backendutvecklare", "Vi jobbar med Java och SQL"))));
        when(repository.findByOwnerIdAndExternalIdIn(OWNER, List.of("1", "2"))).thenReturn(List.of());

        PlatsbankenSearchResult result = service.search(OWNER, MATCH_SORTED, 20, 0);

        assertThat(result.ads()).extracting(PlatsbankenAdResponse::id).containsExactly("2", "1");
        assertThat(result.ads().get(0).matchScore()).isEqualTo(100);
        assertThat(result.ads().get(0).matchedSkills()).containsExactly("Java", "SQL");
        assertThat(result.ads().get(1).matchScore()).isZero();
    }

    @Test
    void search_keepsPlatsbankensOrder_whenNotSortingByMatch() {
        JobSearchCriteria newest = JobSearchCriteria.ofQuery("utvecklare").withSort(SortOrder.NEWEST);
        when(skillService.getSkills(OWNER)).thenReturn(List.of("Java", "SQL"));
        when(client.search(newest, 20, 0)).thenReturn(new PlatsbankenSearchResponse(
                new PlatsbankenSearchResponse.Total(2),
                List.of(adWithText("1", "Frontendutvecklare", "React och CSS"),
                        adWithText("2", "Backendutvecklare", "Vi jobbar med Java och SQL"))));
        when(repository.findByOwnerIdAndExternalIdIn(OWNER, List.of("1", "2"))).thenReturn(List.of());

        PlatsbankenSearchResult result = service.search(OWNER, newest, 20, 0);

        assertThat(result.ads()).extracting(PlatsbankenAdResponse::id).containsExactly("1", "2");
    }

    @Test
    void search_includesPublicationDateAndRequirements() {
        PlatsbankenAd ad = new PlatsbankenAd("7", "Lagerarbetare", new PlatsbankenAd.Employer("Exempellagret AB"),
                new PlatsbankenAd.WorkplaceAddress("Uppsala", null, "Uppsala län"),
                null, null, LocalDateTime.of(2026, 12, 14, 9, 30), false,
                null, null, null, false, false, new PlatsbankenAd.Concept("Heltid"), null,
                new PlatsbankenAd.Concept("Vanlig anställning"), null, null);
        JobSearchCriteria criteria = JobSearchCriteria.ofQuery("lager");
        when(client.search(criteria, 20, 0)).thenReturn(new PlatsbankenSearchResponse(
                new PlatsbankenSearchResponse.Total(1), List.of(ad)));
        when(repository.findByOwnerIdAndExternalIdIn(OWNER, List.of("7"))).thenReturn(List.of());

        PlatsbankenAdResponse response = service.search(OWNER, criteria, 20, 0).ads().get(0);

        assertThat(response.published()).isEqualTo(LocalDateTime.of(2026, 12, 14, 9, 30));
        assertThat(response.region()).isEqualTo("Uppsala län");
        assertThat(response.scope()).isEqualTo("Heltid");
        assertThat(response.employmentType()).isEqualTo("Vanlig anställning");
        assertThat(response.drivingLicenseRequired()).isFalse();
        assertThat(response.experienceRequired()).isFalse();
    }
}
