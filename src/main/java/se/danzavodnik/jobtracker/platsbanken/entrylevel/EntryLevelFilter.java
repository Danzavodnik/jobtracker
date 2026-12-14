package se.danzavodnik.jobtracker.platsbanken.entrylevel;

import org.springframework.stereotype.Component;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Reglerna för instegsjobb, samlade på ett ställe.
 *
 * Grundprincipen: en annons sorteras bara bort om den UTTRYCKLIGEN bryter mot ett krav.
 * Saknas en uppgift släpps annonsen igenom, ibland med en varning. Undantaget är ort:
 * en annons utan ort går inte att ta ställning till och sorteras bort.
 */
@Component
public class EntryLevelFilter {

    static final int MIN_SCOPE_PERCENT = 80;

    /** Ord som avslöjar telefonförsäljning, även när yrket är klassat som "säljare" eller "kundtjänst". */
    private static final List<String> TELEMARKETING_PHRASES = List.of(
            "telefonförsälj",       // telefonförsäljning, telefonförsäljare
            "telefonsälj",          // telefonsäljare
            "telemarketing",
            "telesales",
            "säljare via telefon",
            "försäljning via telefon",
            "försäljning per telefon",
            "sälja via telefon",
            "sälja per telefon"
    );

    // "Detta är INGEN telefonförsäljning" ska inte sortera bort annonsen
    private static final Pattern NEGATED_TELEMARKETING =
            Pattern.compile("(ingen|inte|ej|utan)( någon| med)? (telefonförsälj|telefonsälj|telemarketing)\\p{L}*");

    // "inget krav på körkort" ska INTE räknas som ett krav – därför tas sådana fraser bort först
    private static final Pattern NEGATED_REQUIREMENT =
            Pattern.compile("(inget|inte|ej|icke)( ett)? (krav|måste)");

    private static final List<Pattern> DRIVING_LICENSE_REQUIRED_PATTERNS = List.of(
            Pattern.compile("körkort[^.\\n]{0,30}(är ett krav|krävs|är ett måste|är obligatoriskt)"),
            Pattern.compile("(krav på|kräver|måste ha|krävs)[^.\\n]{0,30}körkort")
    );

    private static final List<Pattern> EXPERIENCE_REQUIRED_PATTERNS = List.of(
            Pattern.compile("minst \\d+ (års|år) [^.\\n]{0,20}erfarenhet"),
            Pattern.compile("erfarenhet[^.\\n]{0,40}(är ett krav|krävs|är ett måste)"),
            Pattern.compile("(krav på|kräver|krävs)[^.\\n]{0,30}erfarenhet"),
            Pattern.compile("(?<![\\p{L}])erfaren(?![\\p{L}])")   // "erfaren lagerarbetare söks"
    );

    public FilterDecision evaluate(PlatsbankenAd ad) {
        // 1. Ort är det enda som MÅSTE finnas
        String location = ad.location();
        if (location == null || location.isBlank()) {
            return FilterDecision.excluded(ExclusionReason.MISSING_LOCATION);
        }

        // 2. Aldrig telefonförsäljning
        if (isTelemarketing(ad)) {
            return FilterDecision.excluded(ExclusionReason.TELEMARKETING);
        }

        // 3. Arbetsgivarens egna markeringar (Platsbanken filtrerar redan på dessa, men vi dubbelkollar)
        if (Boolean.TRUE.equals(ad.experienceRequired())) {
            return FilterDecision.excluded(ExclusionReason.EXPERIENCE_REQUIRED);
        }
        if (Boolean.TRUE.equals(ad.drivingLicenseRequired())) {
            return FilterDecision.excluded(ExclusionReason.DRIVING_LICENSE_REQUIRED);
        }

        // 4. Omfattning: bara bort om den UTTRYCKLIGEN är under 80 %
        Integer scopeMax = ad.scopeMax();
        if (scopeMax != null && scopeMax < MIN_SCOPE_PERCENT) {
            return FilterDecision.excluded(ExclusionReason.PART_TIME_BELOW_80);
        }
        if (isOnCall(ad)) {
            return FilterDecision.excluded(ExclusionReason.ON_CALL_EMPLOYMENT);
        }

        // Annonsen släpps igenom – samla eventuella varningar
        List<AdWarning> warnings = new ArrayList<>();
        if (isScopeUnknown(ad)) {
            warnings.add(AdWarning.UNKNOWN_SCOPE);
        }

        String text = NEGATED_REQUIREMENT.matcher(ad.searchableText()).replaceAll("");
        if (matchesAny(text, EXPERIENCE_REQUIRED_PATTERNS)) {
            warnings.add(AdWarning.MAY_REQUIRE_EXPERIENCE);
        }
        if (matchesAny(text, DRIVING_LICENSE_REQUIRED_PATTERNS)) {
            warnings.add(AdWarning.MAY_REQUIRE_DRIVING_LICENSE);
        }

        return FilterDecision.included(warnings);
    }

    static boolean isTelemarketing(PlatsbankenAd ad) {
        String occupation = (nullToEmpty(ad.occupationLabel()) + " " + nullToEmpty(ad.occupationGroupLabel()))
                .toLowerCase(Locale.ROOT);
        String text = NEGATED_TELEMARKETING.matcher(ad.searchableText()).replaceAll("");
        return TELEMARKETING_PHRASES.stream()
                .anyMatch(phrase -> occupation.contains(phrase) || text.contains(phrase));
    }

    private static boolean isOnCall(PlatsbankenAd ad) {
        String employmentType = ad.employmentTypeLabel();
        return employmentType != null && employmentType.toLowerCase(Locale.ROOT).contains("behovsanställning");
    }

    private static boolean isScopeUnknown(PlatsbankenAd ad) {
        boolean noPercentage = ad.scopeMin() == null && ad.scopeMax() == null;
        boolean notMarkedFullTime = !"heltid".equalsIgnoreCase(nullToEmpty(ad.workingHoursLabel()).trim());
        return noPercentage && notMarkedFullTime;
    }

    private static boolean matchesAny(String text, List<Pattern> patterns) {
        return patterns.stream().anyMatch(pattern -> pattern.matcher(text).find());
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
