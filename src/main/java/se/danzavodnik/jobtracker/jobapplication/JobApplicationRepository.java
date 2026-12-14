package se.danzavodnik.jobtracker.jobapplication;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Alla frågor filtrerar på ägare. Det finns medvetet ingen metod som hämtar "alla ansökningar"
 * för användning i API:et – på så sätt kan ingen controller råka visa någon annans data.
 */
public interface JobApplicationRepository extends JpaRepository<JobApplication, Long> {

    List<JobApplication> findByOwnerIdOrderByCreatedAtDesc(Long ownerId);

    List<JobApplication> findByOwnerIdAndStatusOrderByCreatedAtDesc(Long ownerId, ApplicationStatus status);

    Optional<JobApplication> findByIdAndOwnerId(Long id, Long ownerId);

    boolean existsByOwnerIdAndExternalId(Long ownerId, String externalId);

    List<JobApplication> findByOwnerIdAndExternalIdIn(Long ownerId, Collection<String> externalIds);

    /** Sökta jobb inom ett datumintervall (båda datumen inräknade), äldst först – underlaget till aktivitetsrapporten. */
    List<JobApplication> findByOwnerIdAndAppliedAtBetweenOrderByAppliedAtAscIdAsc(Long ownerId, LocalDate from, LocalDate to);
}
