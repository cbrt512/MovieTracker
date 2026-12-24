package oto.movietracker.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import oto.movietracker.entities.enums.WatchStatus;

/** Changes an item. As PUT replaces it all, a missing progress or note becomes empty. */
public record ItemRequest(
        @NotNull WatchStatus status,
        @Positive Integer currentSeason,
        @Positive Integer currentEpisode,
        @Size(max = 300) String note
) {
}
