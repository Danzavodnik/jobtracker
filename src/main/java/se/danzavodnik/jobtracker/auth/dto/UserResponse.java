package se.danzavodnik.jobtracker.auth.dto;

import se.danzavodnik.jobtracker.user.AppUser;

import java.time.Instant;

public record UserResponse(Long id, String email, Instant createdAt) {

    public static UserResponse from(AppUser user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getCreatedAt());
    }
}
