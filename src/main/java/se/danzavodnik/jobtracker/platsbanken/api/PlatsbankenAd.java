package se.danzavodnik.jobtracker.platsbanken.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

/**
 * En annons så som Platsbankens API skickar den.
 * Vi tar bara med de fält vi behöver – resten ignoreras.
 * Många fält kan saknas (null) eftersom arbetsgivarna inte alltid fyller i dem.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PlatsbankenAd(
        String id,
        String headline,
        Employer employer,
        @JsonProperty("workplace_address") WorkplaceAddress workplaceAddress,
        @JsonProperty("application_deadline") LocalDateTime applicationDeadline,
        @JsonProperty("webpage_url") String webpageUrl,
        @JsonProperty("publication_date") LocalDateTime publicationDate,
        Boolean removed,
        Description description,
        @JsonProperty("must_have") Requirements mustHave,
        @JsonProperty("nice_to_have") Requirements niceToHave,
        @JsonProperty("experience_required") Boolean experienceRequired,
        @JsonProperty("driving_license_required") Boolean drivingLicenseRequired,
        @JsonProperty("working_hours_type") Concept workingHoursType,
        @JsonProperty("scope_of_work") ScopeOfWork scopeOfWork,
        @JsonProperty("employment_type") Concept employmentType,
        Concept occupation,
        @JsonProperty("occupation_group") Concept occupationGroup
) {

    /**
     * Kortare konstruktor med bara grunduppgifterna. Används i tester och där övriga fält inte spelar roll.
     */
    public PlatsbankenAd(String id, String headline, Employer employer, WorkplaceAddress workplaceAddress,
                         LocalDateTime applicationDeadline, String webpageUrl, LocalDateTime publicationDate,
                         Boolean removed) {
        this(id, headline, employer, workplaceAddress, applicationDeadline, webpageUrl, publicationDate, removed,
                null, null, null, null, null, null, null, null, null, null);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Employer(String name) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record WorkplaceAddress(String municipality, String city, String region) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Description(String text) {}

    /** Ett begrepp ur Arbetsförmedlingens taxonomi, t.ex. ett yrke eller "Heltid". */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Concept(String label) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Requirements(List<Concept> skills) {}

    /** Omfattning i procent, t.ex. min 80 och max 100. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ScopeOfWork(Integer min, Integer max) {}

    // ---------- bekväma hjälpmetoder som tål null ----------

    public String employerName() {
        return employer != null ? employer.name() : null;
    }

    public String location() {
        if (workplaceAddress == null) {
            return null;
        }
        return isBlank(workplaceAddress.municipality())
                ? workplaceAddress.city()
                : workplaceAddress.municipality();
    }

    public String descriptionText() {
        return description != null ? description.text() : null;
    }

    public List<String> requiredSkillLabels() {
        return labels(mustHave);
    }

    public List<String> meritSkillLabels() {
        return labels(niceToHave);
    }

    public Integer scopeMin() {
        return scopeOfWork != null ? scopeOfWork.min() : null;
    }

    public Integer scopeMax() {
        return scopeOfWork != null ? scopeOfWork.max() : null;
    }

    /** "100%", "80–100%", "minst 50%", "Heltid" eller null om inget är angivet. */
    public String scopeDescription() {
        Integer min = scopeMin();
        Integer max = scopeMax();
        if (min != null && max != null) {
            return min.equals(max) ? max + "%" : min + "–" + max + "%";
        }
        if (max != null) {
            return max + "%";
        }
        if (min != null) {
            return "minst " + min + "%";
        }
        return workingHoursLabel();
    }

    public String workingHoursLabel() {
        return workingHoursType != null ? workingHoursType.label() : null;
    }

    public String employmentTypeLabel() {
        return employmentType != null ? employmentType.label() : null;
    }

    public String occupationLabel() {
        return occupation != null ? occupation.label() : null;
    }

    public String occupationGroupLabel() {
        return occupationGroup != null ? occupationGroup.label() : null;
    }

    /** Rubrik + annonstext i gemener, för textsökning. */
    public String searchableText() {
        return ((headline == null ? "" : headline) + "\n" + (descriptionText() == null ? "" : descriptionText()))
                .toLowerCase(Locale.ROOT);
    }

    private static List<String> labels(Requirements requirements) {
        if (requirements == null || requirements.skills() == null) {
            return List.of();
        }
        return requirements.skills().stream()
                .filter(concept -> concept != null && concept.label() != null)
                .map(Concept::label)
                .toList();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
