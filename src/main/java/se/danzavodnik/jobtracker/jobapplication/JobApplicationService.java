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
    public List<JobApplication> findAll(ApplicationStatus status) {
        if (status == null) {
            return repository.findAllByOrderByCreatedAtDesc();
        }
        return repository.findByStatusOrderByCreatedAtDesc(status);
    }

    @Transactional(readOnly = true)
    public JobApplication findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new JobApplicationNotFoundException(id));
    }

    public JobApplication create(CreateJobApplicationRequest request) {
        JobApplication application = new JobApplication(
                request.title(), request.company(), ApplicationSource.MANUAL);
        application.setLocation(request.location());
        application.setUrl(request.url());
        application.setDeadline(request.deadline());
        application.setNotes(request.notes());
        return repository.save(application);
    }

    public JobApplication update(Long id, UpdateJobApplicationRequest request) {
        JobApplication application = findById(id);
        application.setTitle(request.title());
        application.setCompany(request.company());
        application.setLocation(request.location());
        application.setUrl(request.url());
        application.setDeadline(request.deadline());
        application.setNotes(request.notes());
        return application;   // inget save() behövs – dirty checking sparar ändringarna
    }

    public JobApplication updateStatus(Long id, ApplicationStatus status) {
        JobApplication application = findById(id);
        application.setStatus(status);
        return application;
    }

    public void delete(Long id) {
        JobApplication application = findById(id);
        repository.delete(application);
    }
}
