package oto.movietracker.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GenreRequest(
        @NotBlank @Size(max = 50) String name
) {

    /** Without the spaces around it, so "Drama " is the same genre as "Drama". Runs before the validation. */
    public GenreRequest {
        name = name == null ? null : name.strip();
    }
}
