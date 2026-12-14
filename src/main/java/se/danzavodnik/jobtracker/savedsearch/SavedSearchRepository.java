package se.danzavodnik.jobtracker.savedsearch;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SavedSearchRepository extends JpaRepository<SavedSearch, Long> {

    List<SavedSearch> findByOwnerIdOrderByCreatedAtDesc(Long ownerId);

    Optional<SavedSearch> findByIdAndOwnerId(Long id, Long ownerId);

    boolean existsByIdAndOwnerId(Long id, Long ownerId);

    long countByOwnerId(Long ownerId);

    // findAll() (från JpaRepository) används bara av schemaläggaren, som kör allas sökningar
}
