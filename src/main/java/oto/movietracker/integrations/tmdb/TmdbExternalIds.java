package oto.movietracker.integrations.tmdb;

import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/** The ids that other sites give to a series. */
@JsonNaming(SnakeCaseStrategy.class)
public record TmdbExternalIds(String imdbId) {
}
