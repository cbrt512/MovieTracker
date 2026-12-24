package oto.movietracker.dto;

import oto.movietracker.entities.enums.MediaType;
import oto.movietracker.integrations.tmdb.TmdbSearchResult;

import java.time.LocalDate;

/** A title on TMDB that an admin can import. */
public record ExternalTitleResponse(
        Integer tmdbId,
        MediaType type,
        String title,
        LocalDate releaseDate,
        String overview,
        boolean alreadyImported
) {
    public static ExternalTitleResponse from(TmdbSearchResult result, MediaType type, boolean alreadyImported) {
        return new ExternalTitleResponse(result.id(), type, result.title(), result.releaseDate(), result.overview(),
                alreadyImported);
    }
}
