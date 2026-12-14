package se.danzavodnik.jobtracker.savedsearch;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "saved_search")
public class SavedSearch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long ownerId;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 200)
    private String query;

    private Instant lastRunAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected SavedSearch() {
        // krävs av JPA
    }

    public SavedSearch(Long ownerId, String name, String query) {
        this.ownerId = ownerId;
        this.name = name;
        this.query = query;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public void markRun(Instant time) {
        this.lastRunAt = time;
    }

    public Long getId() { return id; }
    public Long getOwnerId() { return ownerId; }
    public String getName() { return name; }
    public String getQuery() { return query; }
    public Instant getLastRunAt() { return lastRunAt; }
    public Instant getCreatedAt() { return createdAt; }
}
