package oto.movietracker.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * The whole profile, as PUT replaces it all: without country or bio they become empty. A new password has its own
 * request. {@code currentPassword} is needed only for a new email, because the email is used to log in.
 */
public record ProfileRequest(
        @NotBlank @Email @Size(max = 100) String email,
        @NotBlank @Size(max = 30) String displayName,
        @NotBlank @Size(max = 50) String name,
        @NotBlank @Size(max = 50) String surname,
        @NotNull @Past LocalDate birthDate,
        @Pattern(regexp = "[A-Z]{2}", message = "must be an ISO code of two capital letters, e.g. IT") String country,
        @Size(max = 500) String bio,
        String currentPassword
) {

    /** The display name without the spaces around it, so "Ada " is the same name as "Ada". Runs before the validation. */
    public ProfileRequest {
        displayName = displayName == null ? null : displayName.strip();
    }
}
