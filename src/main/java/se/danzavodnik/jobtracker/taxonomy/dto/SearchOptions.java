package se.danzavodnik.jobtracker.taxonomy.dto;

import java.util.List;

/** Allt gränssnittet behöver för att rita upp sökfiltren. */
public record SearchOptions(
        List<RegionOption> regions,
        List<Option> worktimeExtents,
        List<Option> employmentTypes
) {
    public record Option(String id, String label) {}

    public record RegionOption(String id, String label, List<Option> municipalities) {}
}
