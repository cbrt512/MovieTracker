package oto.movietracker.integrations.tmdb;

import com.fasterxml.jackson.annotation.JsonAlias;

import java.time.LocalDate;

/** A film or a series found by the search. TMDB has other field names for series, hence the two names. */
public record TmdbSearchResult(
        Integer id,
        @JsonAlias({"title", "name"}) String title,
        @JsonAlias({"release_date", "first_air_date"}) LocalDate releaseDate,
        String overview
) {
}
