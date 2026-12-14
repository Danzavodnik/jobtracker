package se.danzavodnik.jobtracker.platsbanken.entrylevel;

/** Varför en annons sorterades bort. */
public enum ExclusionReason {
    MISSING_LOCATION,
    TELEMARKETING,
    EXPERIENCE_REQUIRED,
    DRIVING_LICENSE_REQUIRED,
    PART_TIME_BELOW_80,
    ON_CALL_EMPLOYMENT
}
