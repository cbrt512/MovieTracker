package oto.movietracker.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import oto.movietracker.entities.enums.AiringStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** For a new series and for a change. {@code @Valid} inside the list checks each season too. */
public record SeriesRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 255) String originalTitle,
        @Size(max = 5000) String overview,
        LocalDate releaseDate,
        @Pattern(regexp = "[a-z]{2}", message = "must be an ISO code of two small letters, e.g. en") String originalLanguage,
        @Size(max = 255) @Pattern(regexp = "https?://\\S+", message = "must be a web address") String posterUrl,
        @Pattern(regexp = "tt\\d{7,10}", message = "must be an IMDb id, e.g. tt0133093") String imdbId,
        @NotNull Set<@NotNull UUID> genreIds,
        @NotNull AiringStatus airingStatus,
        @Size(max = 255) String network,
        LocalDate nextEpisodeDate,
        @Size(max = 255) String nextEpisodeName,
        @NotNull List<@NotNull @Valid SeasonRequest> seasons
) implements MediaRequest {
}
