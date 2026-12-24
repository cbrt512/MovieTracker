package oto.movietracker.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import oto.movietracker.entities.enums.WatchStatus;

import java.util.UUID;

/** Puts a title in a list. The progress comes later, with {@link ItemRequest}. */
public record NewItemRequest(
        @NotNull UUID mediaId,
        @NotNull WatchStatus status,
        @Size(max = 300) String note
) {
}
