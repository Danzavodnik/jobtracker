package se.danzavodnik.jobtracker.platsbanken.search;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Allt man kan filtrera på i en sökning. Samma objekt används av den vanliga sökningen,
 * bevakningarna och den bredare sökningen, så filtren fungerar likadant överallt.
 *
 * Kommuner, län, omfattning och anställningsform anges med Arbetsförmedlingens begrepps-id:n
 * (t.ex. "CifL_Rzy_Mku" för Stockholms län). Listan med giltiga id:n hämtas från /api/search-options.
 *
 * @param query               fritext, eller null
 * @param noDrivingLicense    true = bara annonser där körkort INTE krävs
 * @param noExperience        true = bara annonser där erfarenhet INTE krävs
 * @param remoteOnly          true = bara annonser som troligen tillåter distansarbete
 * @param traineeOnly         true = bara traineetjänster
 * @param publishedWithinDays bara annonser publicerade de senaste N dagarna, eller null för alla
 * @param sort                sorteringsordning; null ger RELEVANCE vid fritext, annars NEWEST
 */
public record JobSearchCriteria(
        String query,
        List<String> municipalities,
        List<String> regions,
        boolean noDrivingLicense,
        boolean noExperience,
        List<String> worktimeExtents,
        List<String> employmentTypes,
        boolean remoteOnly,
        boolean traineeOnly,
        Integer publishedWithinDays,
        SortOrder sort
) {

    public static final int MAX_QUERY_LENGTH = 200;
    public static final int MAX_IDS_PER_FILTER = 50;
    public static final int MAX_PUBLISHED_WITHIN_DAYS = 60;

    // Begrepps-id:n består av bokstäver, siffror och understreck. Allt annat avvisas.
    private static final Pattern CONCEPT_ID = Pattern.compile("[A-Za-z0-9_]{1,30}");

    public JobSearchCriteria {
        query = query == null || query.isBlank() ? null : query.trim();
        if (query != null && query.length() > MAX_QUERY_LENGTH) {
            throw new InvalidSearchCriteriaException("Search text is too long (max " + MAX_QUERY_LENGTH + ")");
        }
        municipalities = validIds("municipality", municipalities);
        regions = validIds("region", regions);
        worktimeExtents = validIds("worktimeExtent", worktimeExtents);
        employmentTypes = validIds("employmentType", employmentTypes);
        if (publishedWithinDays != null
                && (publishedWithinDays < 1 || publishedWithinDays > MAX_PUBLISHED_WITHIN_DAYS)) {
            throw new InvalidSearchCriteriaException(
                    "publishedWithinDays must be between 1 and " + MAX_PUBLISHED_WITHIN_DAYS);
        }
        if (sort == null) {
            sort = query != null ? SortOrder.RELEVANCE : SortOrder.NEWEST;
        }
    }

    /** Bara fritext, inga filter. */
    public static JobSearchCriteria ofQuery(String query) {
        return new JobSearchCriteria(query, null, null, false, false, null, null, false, false, null, null);
    }

    public JobSearchCriteria withSort(SortOrder newSort) {
        return new JobSearchCriteria(query, municipalities, regions, noDrivingLicense, noExperience,
                worktimeExtents, employmentTypes, remoteOnly, traineeOnly, publishedWithinDays, newSort);
    }

    public boolean hasLocation() {
        return !municipalities.isEmpty() || !regions.isEmpty();
    }

    /** true om sökningen har fritext eller minst ett filter (sortering räknas inte). */
    public boolean hasAnyCondition() {
        return query != null || hasLocation() || noDrivingLicense || noExperience
                || !worktimeExtents.isEmpty() || !employmentTypes.isEmpty()
                || remoteOnly || traineeOnly || publishedWithinDays != null;
    }

    private static List<String> validIds(String name, List<String> ids) {
        if (ids == null) {
            return List.of();
        }
        List<String> cleaned = ids.stream()
                .filter(id -> id != null && !id.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        if (cleaned.size() > MAX_IDS_PER_FILTER) {
            throw new InvalidSearchCriteriaException("Too many values for " + name);
        }
        for (String id : cleaned) {
            if (!CONCEPT_ID.matcher(id).matches()) {
                throw new InvalidSearchCriteriaException("Invalid " + name + " id: " + id);
            }
        }
        return cleaned;
    }
}
