package oto.movietracker.dto;

import oto.movietracker.entities.Watchlist;

import java.time.Instant;
import java.util.UUID;

/** A list without its items, which have their own address. */
public record WatchlistResponse(
        UUID id,
        String name,
        String description,
        boolean isPublic,
        Instant createdAt,
        long itemCount
) {

    public static WatchlistResponse from(Watchlist watchlist, long itemCount) {
        return new WatchlistResponse(watchlist.getId(), watchlist.getName(), watchlist.getDescription(),
                watchlist.isPublic(), watchlist.getCreatedAt(), itemCount);
    }
}
