package oto.movietracker.dto;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/** What {@link MovieRequest} and {@link SeriesRequest} have in common, so one method can copy it to the entity. */
public interface MediaRequest {

    String title();

    String originalTitle();

    String overview();

    LocalDate releaseDate();

    String originalLanguage();

    String posterUrl();

    String imdbId();

    Set<UUID> genreIds();
}
