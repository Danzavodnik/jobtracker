package se.danzavodnik.jobtracker.jobapplication;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface JobApplicationRepository extends JpaRepository<JobApplication, Long> {

    List<JobApplication> findAllByOrderByCreatedAtDesc();

    List<JobApplication> findByStatusOrderByCreatedAtDesc(ApplicationStatus status);

    boolean existsByExternalId(String externalId);

    List<JobApplication> findByExternalIdIn(Collection<String> externalIds);
}
