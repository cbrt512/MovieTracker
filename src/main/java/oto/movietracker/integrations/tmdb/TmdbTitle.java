package oto.movietracker.integrations.tmdb;

import java.time.LocalDate;
import java.util.List;

/** What {@link TmdbMovie} and {@link TmdbSeries} have in common, so one method can copy it to the entity. */
public interface TmdbTitle {

    Integer id();

    String imdbId();

    String title();

    String originalTitle();

    String overview();

    LocalDate releaseDate();

    String originalLanguage();

    String posterUrl();

    List<TmdbGenre> genres();
}
