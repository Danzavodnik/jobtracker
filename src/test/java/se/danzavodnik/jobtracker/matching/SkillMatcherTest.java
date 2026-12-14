package se.danzavodnik.jobtracker.matching;

import org.junit.jupiter.api.Test;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SkillMatcherTest {

    private final SkillMatcher matcher = new SkillMatcher();

    private PlatsbankenAd ad(String headline, String description, List<String> required, List<String> merits) {
        return new PlatsbankenAd("1", headline, null, null, null, null, null, false,
                new PlatsbankenAd.Description(description),
                new PlatsbankenAd.Requirements(required.stream().map(PlatsbankenAd.Concept::new).toList()),
                new PlatsbankenAd.Requirements(merits.stream().map(PlatsbankenAd.Concept::new).toList()),
                null, null, null, null, null, null, null);
    }

    @Test
    void scoresShareOfUserSkillsFoundInTheAd() {
        PlatsbankenAd ad = ad("Backendutvecklare", "Vi arbetar med Java och PostgreSQL.", List.of(), List.of());

        MatchResult result = matcher.match(List.of("Java", "PostgreSQL", "Kotlin", "Docker"), ad);

        assertThat(result.score()).isEqualTo(50);
        assertThat(result.matchedSkills()).containsExactly("Java", "PostgreSQL");
    }

    @Test
    void isCaseInsensitive() {
        PlatsbankenAd ad = ad("JAVA-UTVECKLARE", "", List.of(), List.of());

        assertThat(matcher.match(List.of("java"), ad).score()).isEqualTo(100);
    }

    @Test
    void matchesWholeWordsOnly() {
        PlatsbankenAd ad = ad("Frontend", "Erfarenhet av JavaScript", List.of(), List.of());

        // "Java" ska inte räknas bara för att "JavaScript" börjar likadant
        assertThat(matcher.match(List.of("Java"), ad).score()).isZero();
    }

    @Test
    void handlesSkillsWithSpecialCharacters() {
        PlatsbankenAd ad = ad("Utvecklare", "Kunskap i C# och C++ krävs", List.of(), List.of());

        MatchResult result = matcher.match(List.of("C#", "C++", "Python"), ad);

        assertThat(result.matchedSkills()).containsExactly("C#", "C++");
    }

    @Test
    void findsSkillsInRequiredAndMeritLists() {
        PlatsbankenAd ad = ad("Utvecklare", "", List.of("Spring Boot"), List.of("Docker"));

        assertThat(matcher.match(List.of("Spring Boot", "Docker"), ad).score()).isEqualTo(100);
    }

    @Test
    void worksWhenAdHasNoTextAtAll() {
        PlatsbankenAd ad = new PlatsbankenAd("1", null, null, null, null, null, null, false);

        assertThat(matcher.match(List.of("Java"), ad).score()).isZero();
    }

    @Test
    void returnsZero_forUserWithoutSkills() {
        PlatsbankenAd ad = ad("Javautvecklare", "Java", List.of(), List.of());

        assertThat(matcher.match(List.of(), ad).score()).isZero();
    }
}
