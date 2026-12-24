package oto.movietracker.integrations.tmdb;

import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

import oto.movietracker.entities.enums.AiringStatus;

import java.time.LocalDate;
import java.util.List;

/** A series as TMDB describes it, with its seasons. */
@JsonNaming(SnakeCaseStrategy.class)
public record TmdbSeries(
        Integer id,
        String name,
        String originalName,
        String overview,
        LocalDate firstAirDate,
        String originalLanguage,
        String posterPath,
        String status,
        List<TmdbGenre> genres,
        List<TmdbSeason> seasons,
        TmdbExternalIds externalIds
) implements TmdbTitle {
    /** Season 0 holds the specials: we leave it out. */
    public TmdbSeries {
        genres = genres == null ? List.of() : genres;
        seasons = seasons == null ? List.of()
                : seasons.stream().filter(season -> season.seasonNumber() > 0).toList();
    }

    // TMDB has other names for these in a series

    @Override
    public String title() {
        return name;
    }

    @Override
    public String originalTitle() {
        return originalName;
    }

    @Override
    public LocalDate releaseDate() {
        return firstAirDate;
    }

    @Override
    public String imdbId() {
        return externalIds == null ? null : TmdbValues.blankToNull(externalIds.imdbId());
    }

    @Override
    public String posterUrl() {
        return TmdbValues.posterUrl(posterPath);
    }

    public AiringStatus airingStatus() {
        return switch (status) {
            case "Returning Series" -> AiringStatus.RUNNING;
            case "Ended" -> AiringStatus.ENDED;
            case "Canceled" -> AiringStatus.CANCELED;
            case "Planned", "In Production", "Pilot" -> AiringStatus.IN_DEVELOPMENT;
            case null, default -> AiringStatus.UNKNOWN;
        };
    }
}
