package se.danzavodnik.jobtracker.savedsearch;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SavedSearchHitRepository extends JpaRepository<SavedSearchHit, Long> {

    // Härledda frågor (Spring läser metodnamnet), som tidigare
    List<SavedSearchHit> findBySavedSearchIdOrderByFoundAtDesc(Long savedSearchId);

    List<SavedSearchHit> findBySavedSearchIdAndSeenFalseOrderByFoundAtDesc(Long savedSearchId);

    // Egen JPQL-fråga: hämtar bara annons-id:n, inte hela objekten
    @Query("SELECT h.adId FROM SavedSearchHit h WHERE h.savedSearch.id = :savedSearchId")
    List<String> findAdIdsBySavedSearchId(@Param("savedSearchId") Long savedSearchId);

    // Räknar osedda träffar för ALLA sparade sökningar i en enda fråga
    @Query("""
            SELECT new se.danzavodnik.jobtracker.savedsearch.UnseenCount(h.savedSearch.id, COUNT(h))
            FROM SavedSearchHit h
            WHERE h.seen = false
            GROUP BY h.savedSearch.id
            """)
    List<UnseenCount> countUnseenPerSavedSearch();

    // UPDATE direkt i databasen, utan att först hämta raderna till Java
    @Modifying
    @Query("UPDATE SavedSearchHit h SET h.seen = true WHERE h.savedSearch.id = :savedSearchId AND h.seen = false")
    int markAllSeen(@Param("savedSearchId") Long savedSearchId);
}
