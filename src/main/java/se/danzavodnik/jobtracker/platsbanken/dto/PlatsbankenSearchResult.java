package se.danzavodnik.jobtracker.platsbanken.dto;

import java.util.List;

public record PlatsbankenSearchResult(
        int total,
        List<PlatsbankenAdResponse> ads
) {}
