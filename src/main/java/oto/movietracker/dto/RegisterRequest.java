package oto.movietracker.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** There is no role and no status here, so nobody can register as an admin. Country and bio may be missing. */
public record RegisterRequest(
        @NotBlank @Email @Size(max = 100) String email,
        @NotBlank @Size(min = 8, max = 72) String password,
        @NotBlank @Size(max = 30) String displayName,
        @NotBlank @Size(max = 50) String name,
        @NotBlank @Size(max = 50) String surname,
        @NotNull @Past LocalDate birthDate,
        @Pattern(regexp = "[A-Z]{2}", message = "must be an ISO code of two capital letters, e.g. IT") String country,
        @Size(max = 500) String bio
) {

    /** The display name without the spaces around it, so "Ada " is the same name as "Ada". Runs before the validation. */
    public RegisterRequest {
        displayName = displayName == null ? null : displayName.strip();
    }
}
