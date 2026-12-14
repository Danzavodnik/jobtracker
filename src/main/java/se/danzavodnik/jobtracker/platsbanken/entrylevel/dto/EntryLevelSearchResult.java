package se.danzavodnik.jobtracker.platsbanken.entrylevel.dto;

import se.danzavodnik.jobtracker.platsbanken.entrylevel.ExclusionReason;
import se.danzavodnik.jobtracker.platsbanken.entrylevel.JobProfile;

import java.util.List;
import java.util.Map;

/**
 * @param scanned  hur många annonser från Platsbanken som gicks igenom
 * @param excluded hur många som sorterades bort, per anledning – så att man ser om filtret är för hårt
 */
public record EntryLevelSearchResult(
        JobProfile profile,
        List<EntryLevelAdResponse> ads,
        int scanned,
        Map<ExclusionReason, Integer> excluded
) {}
