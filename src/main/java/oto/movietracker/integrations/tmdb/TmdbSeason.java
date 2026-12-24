package oto.movietracker.integrations.tmdb;

import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.LocalDate;

@JsonNaming(SnakeCaseStrategy.class)
public record TmdbSeason(
        Integer seasonNumber,
        String name,
        Integer episodeCount,
        LocalDate airDate
) {
}
