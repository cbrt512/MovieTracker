package oto.movietracker.dto;

import oto.movietracker.entities.Season;
import oto.movietracker.entities.Series;
import oto.movietracker.entities.enums.AiringStatus;
import oto.movietracker.entities.enums.MediaType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public record SeriesResponse(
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
        AiringStatus airingStatus,
        String network,
        LocalDate nextEpisodeDate,
        String nextEpisodeName,
        List<SeasonResponse> seasons,
        Instant createdAt,
        Instant externalDataUpdatedAt,
        List<CriticRating> criticRatings,
        CommunityRating communityRating
) implements MediaResponse {
    /**
     * Reads lazy lists, so call it inside a transaction.
     * The seasons are sorted here too: {@code @OrderBy} works only when the list is loaded, not for seasons just added.
     */
    public static SeriesResponse from(Series series, CommunityRating communityRating) {
        return new SeriesResponse(series.getId(), series.getType(), series.getTitle(), series.getOriginalTitle(),
                series.getOverview(), series.getReleaseDate(), series.getOriginalLanguage(), series.getPosterUrl(),
                series.getImdbId(), GenreResponse.fromAll(series.getGenres()),
                series.getAiringStatus(), series.getNetwork(), series.getNextEpisodeDate(), series.getNextEpisodeName(),
                series.getSeasons().stream()
                        .sorted(Comparator.comparing(Season::getSeasonNumber))
                        .map(SeasonResponse::from)
                        .toList(),
                series.getCreatedAt(), series.getExternalDataUpdatedAt(),
                series.getExternalRatings().stream().map(CriticRating::from).toList(),
                communityRating);
    }
}
