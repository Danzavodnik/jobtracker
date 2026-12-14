package se.danzavodnik.jobtracker.skill.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Annotationerna inuti List<...> validerar VARJE element i listan (container element constraints).
 */
public record UpdateSkillsRequest(
        @NotNull(message = "Skills are required")
        @Size(max = 30, message = "At most 30 skills")
        List<@NotBlank @Size(max = 50) String> skills
) {}
