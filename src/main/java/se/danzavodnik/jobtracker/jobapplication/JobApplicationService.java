package se.danzavodnik.jobtracker.jobapplication;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.danzavodnik.jobtracker.jobapplication.dto.CreateJobApplicationRequest;
import se.danzavodnik.jobtracker.jobapplication.dto.UpdateJobApplicationRequest;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
@Transactional
public class JobApplicationService {

    // Datum räknas i svensk tid: en ansökan som skickas 00:30 svensk tid ska få dagens datum, inte gårdagens
    static final ZoneId SWEDEN = ZoneId.of("Europe/Stockholm");

    private final JobApplicationRepository repository;
    private final Clock clock;

    public JobApplicationService(JobApplicationRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<JobApplication> findAll(Long ownerId, ApplicationStatus status) {
        if (status == null) {
            return repository.findByOwnerIdOrderByCreatedAtDesc(ownerId);
        }
        return repository.findByOwnerIdAndStatusOrderByCreatedAtDesc(ownerId, status);
    }

    /**
     * Hittar bara ansökningar som tillhör ownerId. En ansökan som finns men tillhör någon annan
     * behandlas exakt som om den inte fanns.
     */
    @Transactional(readOnly = true)
    public JobApplication findById(Long ownerId, Long id) {
        return repository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new JobApplicationNotFoundException(id));
    }

    public JobApplication create(Long ownerId, CreateJobApplicationRequest request) {
        ApplicationSource source = Boolean.TRUE.equals(request.spontaneous())
                ? ApplicationSource.SPONTANEOUS
                : ApplicationSource.MANUAL;
        JobApplication application = new JobApplication(ownerId, request.title(), request.company(), source);
        application.setLocation(request.location());
        application.setUrl(request.url());
        application.setDeadline(request.deadline());
        application.setNotes(request.notes());
        if (request.status() != null) {
            application.changeStatus(request.status(), today());
        }
        if (request.appliedAt() != null && application.getStatus().meansApplied()) {
            application.setAppliedAt(request.appliedAt());
        }
        return repository.save(application);
    }

    public JobApplication update(Long ownerId, Long id, UpdateJobApplicationRequest request) {
        JobApplication application = findById(ownerId, id);
        application.setTitle(request.title());
        application.setCompany(request.company());
        application.setLocation(request.location());
        application.setUrl(request.url());
        application.setDeadline(request.deadline());
        application.setNotes(request.notes());
        return application;   // inget save() behövs – dirty checking sparar ändringarna
    }

    public JobApplication updateStatus(Long ownerId, Long id, ApplicationStatus status) {
        JobApplication application = findById(ownerId, id);
        application.changeStatus(status, today());
        return application;
    }

    /** Rättar sökdatumet, t.ex. om man markerade jobbet som sökt först några dagar senare. */
    public JobApplication updateAppliedDate(Long ownerId, Long id, LocalDate appliedAt) {
        JobApplication application = findById(ownerId, id);
        if (!application.getStatus().meansApplied()) {
            throw new ApplicationNotAppliedException(id);
        }
        application.setAppliedAt(appliedAt);
        return application;
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(SWEDEN));
    }

    public void delete(Long ownerId, Long id) {
        JobApplication application = findById(ownerId, id);
        repository.delete(application);
    }
}
