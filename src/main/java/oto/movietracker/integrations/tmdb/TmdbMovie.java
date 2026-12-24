package oto.movietracker.integrations.tmdb;

import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** A film as TMDB describes it; {@code release_date} becomes {@code releaseDate}. */
@JsonNaming(SnakeCaseStrategy.class)
public record TmdbMovie(
        Integer id,
        String imdbId,
        String title,
        String originalTitle,
        String overview,
        LocalDate releaseDate,
        String originalLanguage,
        String posterPath,
        Integer runtime,
        BigDecimal revenue,
        List<TmdbGenre> genres
) implements TmdbTitle {
    public TmdbMovie {
        imdbId = TmdbValues.blankToNull(imdbId);
        // 0 means unknown
        runtime = runtime == null || runtime == 0 ? null : runtime;
        revenue = revenue == null || revenue.signum() == 0 ? null : revenue;
        genres = genres == null ? List.of() : genres;
    }

    @Override
    public String posterUrl() {
        return TmdbValues.posterUrl(posterPath);
    }
}
