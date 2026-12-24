package oto.movietracker.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** {@code Integer} and not {@code int}: a missing number is then null, and {@code @NotNull} can refuse it. */
public record SeasonRequest(
        @NotNull @Positive Integer seasonNumber,
        @Size(max = 255) String name,
        @NotNull @PositiveOrZero Integer episodeCount,
        LocalDate airDate
) {
}
