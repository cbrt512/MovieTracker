package oto.movietracker.dto;

import oto.movietracker.entities.enums.WatchStatus;

/** One row of the statistics query: how many titles have this status. */
public record StatusCount(
        WatchStatus status,
        long count
) {
}
