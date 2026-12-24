package oto.movietracker.dto;

import jakarta.validation.constraints.NotBlank;

/** A deleted account does not come back, so the owner proves with the password that they are asking. */
public record DeleteAccountRequest(
        @NotBlank String currentPassword
) {
}
