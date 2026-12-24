package oto.movietracker.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import oto.movietracker.entities.enums.ReviewStatus;

/** The decision about a review. The author can read the note; a missing one removes the old note. */
public record ModerationRequest(
        @NotNull ReviewStatus status,
        @Size(max = 300) String note
) {
}
