package oto.movietracker.dto;

import jakarta.validation.constraints.NotNull;

/** {@code Boolean} and not {@code boolean}: a missing field must give 400, not disable the account. */
public record StatusRequest(
        @NotNull Boolean active
) {
}
