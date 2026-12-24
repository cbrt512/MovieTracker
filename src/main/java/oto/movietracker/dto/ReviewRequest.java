package oto.movietracker.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** For a new review and for a change. {@code Integer}, so a missing rating gives 400 and not 0. */
public record ReviewRequest(
        @NotNull @Min(1) @Max(10) Integer rating,
        @Size(max = 100) String title,
        @Size(max = 2000) String body
) {
}
