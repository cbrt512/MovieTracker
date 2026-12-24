package oto.movietracker.dto;

import oto.movietracker.entities.Movie;
import oto.movietracker.entities.enums.MediaType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record MovieResponse(
        UUID id,
        MediaType type,
        String title,
        String originalTitle,
        String overview,
        LocalDate releaseDate,
        String originalLanguage,
        String posterUrl,
        String imdbId,
        List<GenreResponse> genres,
        Integer runtimeMinutes,
        BigDecimal boxOffice,
        Instant createdAt,
        Instant externalDataUpdatedAt,
        List<CriticRating> criticRatings,
        CommunityRating communityRating
) implements MediaResponse {
    /** Reads lazy lists, so call it inside a transaction. */
    public static MovieResponse from(Movie movie, CommunityRating communityRating) {
        return new MovieResponse(movie.getId(), movie.getType(), movie.getTitle(), movie.getOriginalTitle(),
                movie.getOverview(), movie.getReleaseDate(), movie.getOriginalLanguage(), movie.getPosterUrl(),
                movie.getImdbId(), GenreResponse.fromAll(movie.getGenres()),
                movie.getRuntimeMinutes(), movie.getBoxOffice(),
                movie.getCreatedAt(), movie.getExternalDataUpdatedAt(),
                movie.getExternalRatings().stream().map(CriticRating::from).toList(),
                communityRating);
    }
}
