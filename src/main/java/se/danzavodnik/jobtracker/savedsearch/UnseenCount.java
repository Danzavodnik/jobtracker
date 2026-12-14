package se.danzavodnik.jobtracker.savedsearch;

/**
 * Resultatet av en GROUP BY-fråga: hur många osedda träffar en sparad sökning har.
 */
public record UnseenCount(Long savedSearchId, Long count) {}
