package se.danzavodnik.jobtracker.savedsearch;

import jakarta.persistence.*;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "saved_search_hit")
public class SavedSearchHit {

    private static final int MAX_TEXT_LENGTH = 200;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Många träffar hör till en sparad sökning. LAZY = sökningen hämtas bara om vi faktiskt använder den.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "saved_search_id", nullable = false)
    private SavedSearch savedSearch;

    @Column(nullable = false, length = 100)
    private String adId;

    @Column(nullable = false, length = 200)
    private String title;

    private String employer;
    private String location;
    private LocalDate deadline;
    private String url;

    // Platsbanken anger publiceringstiden i svensk tid, utan tidszon
    private LocalDateTime publishedAt;

    @Column(nullable = false)
    private boolean seen;

    @Column(nullable = false, updatable = false)
    private Instant foundAt;

    protected SavedSearchHit() {
        // krävs av JPA
    }

    public static SavedSearchHit from(SavedSearch savedSearch, PlatsbankenAd ad) {
        SavedSearchHit hit = new SavedSearchHit();
        hit.savedSearch = savedSearch;
        hit.adId = ad.id();
        hit.title = truncate(ad.headline() != null ? ad.headline() : "(no title)");
        hit.employer = truncate(ad.employerName());
        hit.location = truncate(ad.location());
        hit.deadline = ad.applicationDeadline() != null ? ad.applicationDeadline().toLocalDate() : null;
        hit.url = ad.webpageUrl();
        hit.publishedAt = ad.publicationDate();
        hit.seen = false;
        return hit;
    }

    @PrePersist
    void onCreate() {
        this.foundAt = Instant.now();
    }

    private static String truncate(String text) {
        if (text == null || text.length() <= MAX_TEXT_LENGTH) {
            return text;
        }
        return text.substring(0, MAX_TEXT_LENGTH);
    }

    public Long getId() { return id; }
    public SavedSearch getSavedSearch() { return savedSearch; }
    public String getAdId() { return adId; }
    public String getTitle() { return title; }
    public String getEmployer() { return employer; }
    public String getLocation() { return location; }
    public LocalDate getDeadline() { return deadline; }
    public String getUrl() { return url; }
    public LocalDateTime getPublishedAt() { return publishedAt; }
    public boolean isSeen() { return seen; }
    public Instant getFoundAt() { return foundAt; }
}
