package oto.movietracker.dto;

import jakarta.validation.constraints.NotBlank;

/** No length rules here: a password that breaks them is simply a wrong password. */
public record LoginRequest(
        @NotBlank String email,
        @NotBlank String password
) {
}
