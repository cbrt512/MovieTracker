package oto.movietracker.dto;

import oto.movietracker.entities.Media;
import oto.movietracker.entities.enums.MediaType;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** A title in a list. The whole title is in {@link MovieResponse} or {@link SeriesResponse}. */
public record MediaSummary(
        UUID id,
        MediaType type,
        String title,
        LocalDate releaseDate,
        String posterUrl,
        List<GenreResponse> genres
) {
    public static MediaSummary from(Media media) {
        return new MediaSummary(media.getId(), media.getType(), media.getTitle(), media.getReleaseDate(),
                media.getPosterUrl(), GenreResponse.fromAll(media.getGenres()));
    }
}
