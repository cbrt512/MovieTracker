package oto.movietracker.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import oto.movietracker.entities.enums.MediaType;

/** TMDB numbers movies and series separately, so the number alone is not enough. */
public record ImportRequest(
        @NotNull @Positive Integer tmdbId,
        @NotNull MediaType type
) {
}
