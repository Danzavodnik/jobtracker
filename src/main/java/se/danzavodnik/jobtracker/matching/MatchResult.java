package se.danzavodnik.jobtracker.matching;

import java.util.List;

/**
 * @param score         0–100: hur stor andel av användarens färdigheter som finns i annonsen
 * @param matchedSkills vilka av användarens färdigheter som hittades
 */
public record MatchResult(int score, List<String> matchedSkills) {}
