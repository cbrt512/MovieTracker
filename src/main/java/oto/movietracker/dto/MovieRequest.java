package oto.movietracker.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/** For a new movie and for a change. Only the title and the genres are required; the genres may be an empty list. */
public record MovieRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 255) String originalTitle,
        @Size(max = 5000) String overview,
        LocalDate releaseDate,
        @Pattern(regexp = "[a-z]{2}", message = "must be an ISO code of two small letters, e.g. en") String originalLanguage,
        @Size(max = 255) @Pattern(regexp = "https?://\\S+", message = "must be a web address") String posterUrl,
        @Pattern(regexp = "tt\\d{7,10}", message = "must be an IMDb id, e.g. tt0133093") String imdbId,
        @NotNull Set<@NotNull UUID> genreIds,
        @Positive Integer runtimeMinutes,
        @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal boxOffice
) implements MediaRequest {
}
