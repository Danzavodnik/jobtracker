package se.danzavodnik.jobtracker.jobapplication;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "job_application")
public class JobApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Ägaren lagras som ett id, inte som ett AppUser-objekt: ansökan behöver aldrig ladda användaren.
    @Column(nullable = false, updatable = false)
    private Long ownerId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 200)
    private String company;

    private String location;
    private String url;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApplicationStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApplicationSource source;

    private String externalId;

    private LocalDate deadline;

    // Datumet då ansökan skickades. Sätts automatiskt när statusen blir "Sökt", men kan ändras i efterhand.
    private LocalDate appliedAt;

    @Column(columnDefinition = "text")
    private String notes;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected JobApplication() {
        // krävs av JPA
    }

    public JobApplication(Long ownerId, String title, String company, ApplicationSource source) {
        this.ownerId = ownerId;
        this.title = title;
        this.company = company;
        this.source = source;
        this.status = ApplicationStatus.INTERESTED;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    // --- getters ---

    public Long getId() { return id; }
    public Long getOwnerId() { return ownerId; }
    public String getTitle() { return title; }
    public String getCompany() { return company; }
    public String getLocation() { return location; }
    public String getUrl() { return url; }
    public ApplicationStatus getStatus() { return status; }
    public ApplicationSource getSource() { return source; }
    public String getExternalId() { return externalId; }
    public LocalDate getDeadline() { return deadline; }
    public LocalDate getAppliedAt() { return appliedAt; }
    public String getNotes() { return notes; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    // --- setters, bara för fält som får ändras ---

    public void setTitle(String title) { this.title = title; }
    public void setCompany(String company) { this.company = company; }
    public void setLocation(String location) { this.location = location; }
    public void setUrl(String url) { this.url = url; }
    public void setStatus(ApplicationStatus status) { this.status = status; }
    public void setAppliedAt(LocalDate appliedAt) { this.appliedAt = appliedAt; }

    /**
     * Byter status och håller sökdatumet i takt med den:
     * - första gången ansökan räknas som skickad sätts datumet till today
     * - ett datum som redan finns skrivs inte över (en intervju flyttar inte sökdatumet)
     * - backar man till "intresserad" tas datumet bort, eftersom jobbet då inte är sökt
     */
    public void changeStatus(ApplicationStatus newStatus, LocalDate today) {
        this.status = newStatus;
        if (!newStatus.meansApplied()) {
            this.appliedAt = null;
        } else if (this.appliedAt == null) {
            this.appliedAt = today;
        }
    }
    public void setExternalId(String externalId) { this.externalId = externalId; }
    public void setDeadline(LocalDate deadline) { this.deadline = deadline; }
    public void setNotes(String notes) { this.notes = notes; }
}
