package se.danzavodnik.jobtracker.matching;

import org.springframework.stereotype.Component;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Räknar ut hur väl en annons passar användarens färdigheter.
 *
 * En färdighet räknas som träff om den finns bland annonsens krav eller meriter, i rubriken
 * eller i annonstexten. Matchningen sker på hela ord: "Java" ska inte matcha "JavaScript".
 */
@Component
public class SkillMatcher {

    public MatchResult match(List<String> userSkills, PlatsbankenAd ad) {
        if (userSkills.isEmpty()) {
            return new MatchResult(0, List.of());
        }

        String searchableText = String.join("\n",
                nullToEmpty(ad.headline()),
                nullToEmpty(ad.descriptionText()),
                String.join("\n", ad.requiredSkillLabels()),
                String.join("\n", ad.meritSkillLabels())
        ).toLowerCase(Locale.ROOT);

        List<String> matched = new ArrayList<>();
        for (String skill : userSkills) {
            if (containsWholeWord(searchableText, skill.toLowerCase(Locale.ROOT))) {
                matched.add(skill);
            }
        }

        int score = Math.round(100f * matched.size() / userSkills.size());
        return new MatchResult(score, matched);
    }

    /**
     * Pattern.quote gör att tecken som "+" och "#" i "C++" och "C#" tolkas bokstavligt.
     * (?<![\p{L}\p{N}]) och (?![\p{L}\p{N}]) betyder "ingen bokstav eller siffra direkt före/efter".
     */
    static boolean containsWholeWord(String text, String word) {
        Pattern pattern = Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(word) + "(?![\\p{L}\\p{N}])");
        return pattern.matcher(text).find();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
