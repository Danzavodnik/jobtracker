package se.danzavodnik.jobtracker.platsbanken.search;

/**
 * Sorteringsordningar för sökningen. De flesta skickas vidare till Platsbanken,
 * MATCH räknas ut av oss (hur väl annonsen matchar användarens färdigheter).
 */
public enum SortOrder {
    RELEVANCE("relevance"),
    NEWEST("pubdate-desc"),
    DEADLINE("applydate-asc"),
    MATCH("relevance");

    private final String apiValue;

    SortOrder(String apiValue) {
        this.apiValue = apiValue;
    }

    /** Värdet som Platsbankens sort-parameter förväntar sig. */
    public String apiValue() {
        return apiValue;
    }
}
