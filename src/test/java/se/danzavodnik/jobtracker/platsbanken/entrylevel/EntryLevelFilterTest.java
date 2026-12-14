package se.danzavodnik.jobtracker.platsbanken.entrylevel;

import org.junit.jupiter.api.Test;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Ett test per regel, plus kantfallen. Det här är appens viktigaste affärslogik för instegsjobb,
 * så varje regel ska vara bevisad.
 */
class EntryLevelFilterTest {

    private final EntryLevelFilter filter = new EntryLevelFilter();

    /** Bygger annonser steg för steg, så att varje test bara anger det som är relevant. */
    private static class AdBuilder {
        String headline = "Butiksbiträde";
        String description = "Vi söker ett glatt butiksbiträde.";
        String municipality = "Umeå";
        Boolean experienceRequired = false;
        Boolean drivingLicenseRequired = false;
        String workingHours = "Heltid";
        Integer scopeMin = 100;
        Integer scopeMax = 100;
        String employmentType = "Vanlig anställning";
        String occupation = "Butikssäljare, fackhandel";
        String occupationGroup = "Butikspersonal";

        AdBuilder headline(String value) { headline = value; return this; }
        AdBuilder description(String value) { description = value; return this; }
        AdBuilder municipality(String value) { municipality = value; return this; }
        AdBuilder experienceRequired(Boolean value) { experienceRequired = value; return this; }
        AdBuilder drivingLicenseRequired(Boolean value) { drivingLicenseRequired = value; return this; }
        AdBuilder workingHours(String value) { workingHours = value; return this; }
        AdBuilder scope(Integer min, Integer max) { scopeMin = min; scopeMax = max; return this; }
        AdBuilder employmentType(String value) { employmentType = value; return this; }
        AdBuilder occupation(String value) { occupation = value; return this; }

        PlatsbankenAd build() {
            return new PlatsbankenAd("1", headline, new PlatsbankenAd.Employer("Acme AB"),
                    municipality == null ? null : new PlatsbankenAd.WorkplaceAddress(municipality, null, null),
                    null, null, null, false,
                    new PlatsbankenAd.Description(description), null, null,
                    experienceRequired, drivingLicenseRequired,
                    workingHours == null ? null : new PlatsbankenAd.Concept(workingHours),
                    new PlatsbankenAd.ScopeOfWork(scopeMin, scopeMax),
                    employmentType == null ? null : new PlatsbankenAd.Concept(employmentType),
                    occupation == null ? null : new PlatsbankenAd.Concept(occupation),
                    occupationGroup == null ? null : new PlatsbankenAd.Concept(occupationGroup));
        }
    }

    private static AdBuilder ad() {
        return new AdBuilder();
    }

    // ---------- den perfekta annonsen ----------

    @Test
    void fullTimeAdWithoutRequirements_isIncludedWithoutWarnings() {
        FilterDecision decision = filter.evaluate(ad().build());

        assertThat(decision.isIncluded()).isTrue();
        assertThat(decision.warnings()).isEmpty();
    }

    // ---------- ort ----------

    @Test
    void adWithoutLocation_isExcluded() {
        assertThat(filter.evaluate(ad().municipality(null).build()).exclusion())
                .isEqualTo(ExclusionReason.MISSING_LOCATION);
        assertThat(filter.evaluate(ad().municipality("  ").build()).exclusion())
                .isEqualTo(ExclusionReason.MISSING_LOCATION);
    }

    // ---------- telefonförsäljning ----------

    @Test
    void telemarketingOccupation_isExcluded() {
        FilterDecision decision = filter.evaluate(ad().occupation("Telefonförsäljare").build());

        assertThat(decision.exclusion()).isEqualTo(ExclusionReason.TELEMARKETING);
    }

    @Test
    void telemarketingInText_isExcluded_evenWhenOccupationSaysSomethingElse() {
        FilterDecision decision = filter.evaluate(ad()
                .occupation("Kundtjänstmedarbetare")
                .description("Du kommer att arbeta med försäljning via telefon mot företag.")
                .build());

        assertThat(decision.exclusion()).isEqualTo(ExclusionReason.TELEMARKETING);
    }

    @Test
    void telemarketingInHeadline_isExcluded() {
        assertThat(filter.evaluate(ad().headline("Säljare inom TELEMARKETING").build()).exclusion())
                .isEqualTo(ExclusionReason.TELEMARKETING);
    }

    @Test
    void adThatSaysItIsNotTelemarketing_isIncluded() {
        FilterDecision decision = filter.evaluate(ad()
                .description("Kundtjänst för inkommande samtal. Detta är ingen telefonförsäljning!")
                .build());

        assertThat(decision.isIncluded()).isTrue();
    }

    // ---------- erfarenhet och körkort ----------

    @Test
    void experienceRequiredFlag_isExcluded() {
        assertThat(filter.evaluate(ad().experienceRequired(true).build()).exclusion())
                .isEqualTo(ExclusionReason.EXPERIENCE_REQUIRED);
    }

    @Test
    void drivingLicenseRequiredFlag_isExcluded() {
        assertThat(filter.evaluate(ad().drivingLicenseRequired(true).build()).exclusion())
                .isEqualTo(ExclusionReason.DRIVING_LICENSE_REQUIRED);
    }

    @Test
    void missingFlags_areNotExcluded() {
        FilterDecision decision = filter.evaluate(ad().experienceRequired(null).drivingLicenseRequired(null).build());

        assertThat(decision.isIncluded()).isTrue();
    }

    @Test
    void textThatContradictsTheExperienceFlag_givesWarning() {
        FilterDecision decision = filter.evaluate(ad()
                .headline("Trygg och erfaren personlig assistent söks")
                .build());

        assertThat(decision.isIncluded()).isTrue();
        assertThat(decision.warnings()).contains(AdWarning.MAY_REQUIRE_EXPERIENCE);
    }

    @Test
    void minimumYearsOfExperience_givesWarning() {
        FilterDecision decision = filter.evaluate(ad().description("Vi söker dig med minst 2 års erfarenhet.").build());

        assertThat(decision.warnings()).contains(AdWarning.MAY_REQUIRE_EXPERIENCE);
    }

    @Test
    void experienceAsMerit_givesNoWarning() {
        FilterDecision decision = filter.evaluate(ad()
                .description("Erfarenhet från butik är meriterande men inget krav.")
                .build());

        assertThat(decision.warnings()).doesNotContain(AdWarning.MAY_REQUIRE_EXPERIENCE);
    }

    @Test
    void drivingLicenseDemandedInText_givesWarning() {
        FilterDecision decision = filter.evaluate(ad().description("B-körkort är ett krav för tjänsten.").build());

        assertThat(decision.warnings()).contains(AdWarning.MAY_REQUIRE_DRIVING_LICENSE);
    }

    @Test
    void noDrivingLicenseRequirement_givesNoWarning() {
        FilterDecision decision = filter.evaluate(ad().description("Det är inget krav på körkort.").build());

        assertThat(decision.warnings()).doesNotContain(AdWarning.MAY_REQUIRE_DRIVING_LICENSE);
    }

    @Test
    void drivingLicenseAsMerit_givesNoWarning() {
        FilterDecision decision = filter.evaluate(ad().description("Körkort är meriterande.").build());

        assertThat(decision.warnings()).isEmpty();
    }

    // ---------- omfattning ----------

    @Test
    void eightyPercent_isIncluded() {
        assertThat(filter.evaluate(ad().workingHours("Deltid").scope(80, 80).build()).isIncluded()).isTrue();
    }

    @Test
    void partTimeBelowEighty_isExcluded() {
        assertThat(filter.evaluate(ad().workingHours("Deltid").scope(50, 75).build()).exclusion())
                .isEqualTo(ExclusionReason.PART_TIME_BELOW_80);
    }

    @Test
    void rangeThatReachesEighty_isIncluded() {
        assertThat(filter.evaluate(ad().workingHours("Deltid").scope(50, 80).build()).isIncluded()).isTrue();
    }

    @Test
    void unknownScope_isIncludedWithWarning() {
        FilterDecision decision = filter.evaluate(ad().workingHours(null).scope(null, null).build());

        assertThat(decision.isIncluded()).isTrue();
        assertThat(decision.warnings()).containsExactly(AdWarning.UNKNOWN_SCOPE);
    }

    @Test
    void fullTimeWithoutPercentage_isIncludedWithoutWarning() {
        FilterDecision decision = filter.evaluate(ad().workingHours("Heltid").scope(null, null).build());

        assertThat(decision.warnings()).doesNotContain(AdWarning.UNKNOWN_SCOPE);
    }

    @Test
    void onCallEmployment_isExcluded() {
        assertThat(filter.evaluate(ad().employmentType("Behovsanställning").scope(null, null).build()).exclusion())
                .isEqualTo(ExclusionReason.ON_CALL_EMPLOYMENT);
    }

    // ---------- saknade uppgifter ----------

    @Test
    void adWithOnlyLocation_isIncluded() {
        // Allt utom ort saknas – ska ändå visas, eftersom inget uttryckligen bryter mot kraven
        PlatsbankenAd bare = new PlatsbankenAd("1", null, null,
                new PlatsbankenAd.WorkplaceAddress("Luleå", null, null), null, null, null, false);

        FilterDecision decision = filter.evaluate(bare);

        assertThat(decision.isIncluded()).isTrue();
        assertThat(decision.warnings()).containsExactly(AdWarning.UNKNOWN_SCOPE);
    }
}
