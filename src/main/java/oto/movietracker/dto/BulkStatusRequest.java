package oto.movietracker.dto;

import jakarta.validation.constraints.NotNull;

import oto.movietracker.entities.enums.WatchStatus;

/** Gives all items of a list that have the first status the second one. */
public record BulkStatusRequest(
        @NotNull WatchStatus fromStatus,
        @NotNull WatchStatus toStatus
) {
}
