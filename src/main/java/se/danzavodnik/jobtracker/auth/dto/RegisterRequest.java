package se.danzavodnik.jobtracker.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        @Size(max = 254)
        String email,

        // Längd är viktigare än krångliga teckenregler. Max finns för att skydda servern mot jättelånga indata.
        @NotBlank(message = "Password is required")
        @Size(min = 12, max = 128, message = "Password must be between 12 and 128 characters")
        String password
) {
    @Override
    public String toString() {
        return "RegisterRequest[email=" + email + ", password=***]";   // lösenordet hamnar aldrig i loggar
    }
}
