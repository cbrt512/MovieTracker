package oto.movietracker.dto;

import oto.movietracker.entities.enums.WatchStatus;

import java.util.List;
import java.util.Map;

/** The numbers of one user. Every status is in the map, with 0 if needed. The average is null without reviews. */
public record StatsResponse(
        Map<WatchStatus, Long> titlesByStatus,
        long movieMinutesWatched,
        Double averageRating,
        List<FavouriteGenre> favouriteGenres
) {
}
