package oto.movietracker.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** For a new list and for a change. {@code Boolean}, so a missing {@code isPublic} gives 400 and not a private list. */
public record WatchlistRequest(
        @NotBlank @Size(max = 60) String name,
        @Size(max = 300) String description,
        @NotNull Boolean isPublic
) {

    /** Without the spaces around it, so "Crime " is the same name as "Crime". Runs before the validation. */
    public WatchlistRequest {
        name = name == null ? null : name.strip();
    }
}
