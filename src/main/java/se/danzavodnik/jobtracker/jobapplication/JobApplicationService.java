package se.danzavodnik.jobtracker.jobapplication;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.danzavodnik.jobtracker.jobapplication.dto.CreateJobApplicationRequest;
import se.danzavodnik.jobtracker.jobapplication.dto.UpdateJobApplicationRequest;

import java.util.List;

@Service
@Transactional
public class JobApplicationService {

    private final JobApplicationRepository repository;

    public JobApplicationService(JobApplicationRepository repository) {
        this.repository = repository;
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
        JobApplication application = new JobApplication(
                ownerId, request.title(), request.company(), ApplicationSource.MANUAL);
        application.setLocation(request.location());
        application.setUrl(request.url());
        application.setDeadline(request.deadline());
        application.setNotes(request.notes());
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
        application.setStatus(status);
        return application;
    }

    public void delete(Long ownerId, Long id) {
        JobApplication application = findById(ownerId, id);
        repository.delete(application);
    }
}
