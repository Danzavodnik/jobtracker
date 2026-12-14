package se.danzavodnik.jobtracker.jobapplication;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.danzavodnik.jobtracker.jobapplication.dto.CreateJobApplicationRequest;
import se.danzavodnik.jobtracker.jobapplication.dto.UpdateJobApplicationRequest;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JobApplicationServiceTest {

    private static final Long OWNER = 1L;

    @Mock
    private JobApplicationRepository repository;

    @InjectMocks
    private JobApplicationService service;

    private JobApplication existingApplication() {
        JobApplication application = new JobApplication(OWNER, "Javautvecklare", "Acme AB", ApplicationSource.MANUAL);
        application.setLocation("Stockholm");
        return application;
    }

    // ---------- findAll ----------

    @Test
    void findAll_withoutStatus_returnsOwnersApplicationsNewestFirst() {
        when(repository.findByOwnerIdOrderByCreatedAtDesc(OWNER)).thenReturn(List.of(existingApplication()));

        List<JobApplication> result = service.findAll(OWNER, null);

        assertThat(result).hasSize(1);
        verify(repository, never()).findByOwnerIdAndStatusOrderByCreatedAtDesc(any(), any());
    }

    @Test
    void findAll_withStatus_filtersOnOwnerAndStatus() {
        when(repository.findByOwnerIdAndStatusOrderByCreatedAtDesc(OWNER, ApplicationStatus.APPLIED)).thenReturn(List.of());

        service.findAll(OWNER, ApplicationStatus.APPLIED);

        verify(repository).findByOwnerIdAndStatusOrderByCreatedAtDesc(OWNER, ApplicationStatus.APPLIED);
    }

    // ---------- findById ----------

    @Test
    void findById_throwsNotFound_whenMissingOrOwnedBySomeoneElse() {
        when(repository.findByIdAndOwnerId(99L, OWNER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(OWNER, 99L))
                .isInstanceOf(JobApplicationNotFoundException.class)
                .hasMessageContaining("99");
    }

    // ---------- create ----------

    @Test
    void create_setsOwnerManualSourceAndInterestedStatus() {
        when(repository.save(any(JobApplication.class))).thenAnswer(inv -> inv.getArgument(0));
        var request = new CreateJobApplicationRequest(
                "Javautvecklare", "Acme AB", "Stockholm", "https://example.com", LocalDate.of(2026, 12, 31), "Anteckning");

        JobApplication result = service.create(OWNER, request);

        assertThat(result.getOwnerId()).isEqualTo(OWNER);
        assertThat(result.getTitle()).isEqualTo("Javautvecklare");
        assertThat(result.getDeadline()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(result.getSource()).isEqualTo(ApplicationSource.MANUAL);
        assertThat(result.getStatus()).isEqualTo(ApplicationStatus.INTERESTED);
    }

    // ---------- update ----------

    @Test
    void update_changesFields_withoutCallingSave() {
        JobApplication existing = existingApplication();
        when(repository.findByIdAndOwnerId(1L, OWNER)).thenReturn(Optional.of(existing));
        var request = new UpdateJobApplicationRequest(
                "Backendutvecklare", "Beta AB", "Göteborg", null, null, "Ny anteckning");

        JobApplication result = service.update(OWNER, 1L, request);

        assertThat(result.getTitle()).isEqualTo("Backendutvecklare");
        assertThat(result.getCompany()).isEqualTo("Beta AB");
        assertThat(result.getLocation()).isEqualTo("Göteborg");
        assertThat(result.getNotes()).isEqualTo("Ny anteckning");
        // dirty checking: inom en transaktion sparar Hibernate ändringarna själv
        verify(repository, never()).save(any());
    }

    @Test
    void update_throwsNotFound_whenMissing() {
        when(repository.findByIdAndOwnerId(99L, OWNER)).thenReturn(Optional.empty());
        var request = new UpdateJobApplicationRequest("Titel", "Företag", null, null, null, null);

        assertThatThrownBy(() -> service.update(OWNER, 99L, request))
                .isInstanceOf(JobApplicationNotFoundException.class);
    }

    // ---------- updateStatus ----------

    @Test
    void updateStatus_changesStatus() {
        JobApplication existing = existingApplication();
        when(repository.findByIdAndOwnerId(1L, OWNER)).thenReturn(Optional.of(existing));

        JobApplication result = service.updateStatus(OWNER, 1L, ApplicationStatus.INTERVIEW);

        assertThat(result.getStatus()).isEqualTo(ApplicationStatus.INTERVIEW);
    }

    // ---------- delete ----------

    @Test
    void delete_removesApplication_whenItExists() {
        JobApplication existing = existingApplication();
        when(repository.findByIdAndOwnerId(1L, OWNER)).thenReturn(Optional.of(existing));

        service.delete(OWNER, 1L);

        verify(repository).delete(existing);
    }

    @Test
    void delete_throwsNotFound_andDeletesNothing_whenMissing() {
        when(repository.findByIdAndOwnerId(99L, OWNER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(OWNER, 99L))
                .isInstanceOf(JobApplicationNotFoundException.class);
        verify(repository, never()).delete(any());
    }
}
