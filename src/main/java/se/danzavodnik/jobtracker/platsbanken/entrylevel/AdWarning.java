package se.danzavodnik.jobtracker.platsbanken.entrylevel;

/**
 * Något som är värt att dubbelkolla, men som inte är skäl nog att sortera bort annonsen.
 * Används när uppgifter saknas eller när annonstexten säger emot arbetsgivarens egna val.
 */
public enum AdWarning {
    /** Omfattning (heltid/procent) är inte angiven. */
    UNKNOWN_SCOPE,
    /** Annonsen är markerad "ingen erfarenhet krävs", men texten verkar kräva det. */
    MAY_REQUIRE_EXPERIENCE,
    /** Annonsen är markerad "inget körkort krävs", men texten verkar kräva det. */
    MAY_REQUIRE_DRIVING_LICENSE
}
