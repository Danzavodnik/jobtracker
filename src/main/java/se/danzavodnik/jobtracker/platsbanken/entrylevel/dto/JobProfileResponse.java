package se.danzavodnik.jobtracker.platsbanken.entrylevel.dto;

import se.danzavodnik.jobtracker.platsbanken.entrylevel.JobProfile;

public record JobProfileResponse(String id, String label, String description) {

    public static JobProfileResponse from(JobProfile profile) {
        return new JobProfileResponse(profile.name(), profile.label(), profile.description());
    }
}
