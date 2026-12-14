package se.danzavodnik.jobtracker.savedsearch;

import jakarta.persistence.*;
import se.danzavodnik.jobtracker.common.StringListConverter;
import se.danzavodnik.jobtracker.platsbanken.search.JobSearchCriteria;
import se.danzavodnik.jobtracker.platsbanken.search.SortOrder;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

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

    // Fritext är valfri: en bevakning kan också vara "alla nya jobb i Uppsala utan körkortskrav"
    @Column(length = 200)
    private String query;

    // ---------- filter ----------

    @Convert(converter = StringListConverter.class)
    @Column(length = 1000)
    private List<String> municipalities = new ArrayList<>();

    @Convert(converter = StringListConverter.class)
    @Column(length = 1000)
    private List<String> regions = new ArrayList<>();

    @Convert(converter = StringListConverter.class)
    @Column(length = 500)
    private List<String> worktimeExtents = new ArrayList<>();

    @Convert(converter = StringListConverter.class)
    @Column(length = 500)
    private List<String> employmentTypes = new ArrayList<>();

    @Column(nullable = false)
    private boolean noDrivingLicense;

    @Column(nullable = false)
    private boolean noExperience;

    @Column(nullable = false)
    private boolean remoteOnly;

    @Column(nullable = false)
    private boolean traineeOnly;

    private Instant lastRunAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected SavedSearch() {
        // krävs av JPA
    }

    /** En sökning med bara fritext. */
    public SavedSearch(Long ownerId, String name, String query) {
        this(ownerId, name, JobSearchCriteria.ofQuery(query));
    }

    public SavedSearch(Long ownerId, String name, JobSearchCriteria criteria) {
        this.ownerId = ownerId;
        this.name = name;
        this.query = criteria.query();
        this.municipalities = new ArrayList<>(criteria.municipalities());
        this.regions = new ArrayList<>(criteria.regions());
        this.worktimeExtents = new ArrayList<>(criteria.worktimeExtents());
        this.employmentTypes = new ArrayList<>(criteria.employmentTypes());
        this.noDrivingLicense = criteria.noDrivingLicense();
        this.noExperience = criteria.noExperience();
        this.remoteOnly = criteria.remoteOnly();
        this.traineeOnly = criteria.traineeOnly();
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public void markRun(Instant time) {
        this.lastRunAt = time;
    }

    /**
     * Sökkriterierna för en körning. Bevakningen vill alltid ha de nyaste annonserna först,
     * och utan tidsgräns, eftersom vi själva håller reda på vilka annonser som redan är sedda.
     */
    public JobSearchCriteria toCriteria() {
        return new JobSearchCriteria(query, municipalities, regions, noDrivingLicense, noExperience,
                worktimeExtents, employmentTypes, remoteOnly, traineeOnly, null, SortOrder.NEWEST);
    }

    public Long getId() { return id; }
    public Long getOwnerId() { return ownerId; }
    public String getName() { return name; }
    public String getQuery() { return query; }
    public List<String> getMunicipalities() { return List.copyOf(municipalities); }
    public List<String> getRegions() { return List.copyOf(regions); }
    public List<String> getWorktimeExtents() { return List.copyOf(worktimeExtents); }
    public List<String> getEmploymentTypes() { return List.copyOf(employmentTypes); }
    public boolean isNoDrivingLicense() { return noDrivingLicense; }
    public boolean isNoExperience() { return noExperience; }
    public boolean isRemoteOnly() { return remoteOnly; }
    public boolean isTraineeOnly() { return traineeOnly; }
    public Instant getLastRunAt() { return lastRunAt; }
    public Instant getCreatedAt() { return createdAt; }
}
