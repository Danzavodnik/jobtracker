package se.danzavodnik.jobtracker.platsbanken.entrylevel;

import java.util.List;

/**
 * Resultatet av att köra en annons genom filtret.
 *
 * @param exclusion null om annonsen släpps igenom, annars anledningen till att den sorterades bort
 * @param warnings  saker att dubbelkolla för annonser som släpps igenom
 */
public record FilterDecision(ExclusionReason exclusion, List<AdWarning> warnings) {

    public static FilterDecision excluded(ExclusionReason reason) {
        return new FilterDecision(reason, List.of());
    }

    public static FilterDecision included(List<AdWarning> warnings) {
        return new FilterDecision(null, List.copyOf(warnings));
    }

    public boolean isIncluded() {
        return exclusion == null;
    }
}
