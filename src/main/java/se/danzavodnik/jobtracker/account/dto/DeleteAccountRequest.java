package se.danzavodnik.jobtracker.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Lösenordet krävs igen, så att en stulen token inte räcker för att radera kontot. */
public record DeleteAccountRequest(
        @NotBlank @Size(max = 128) String password
) {
    @Override
    public String toString() {
        return "DeleteAccountRequest[password=***]";
    }
}
