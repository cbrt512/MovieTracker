package oto.movietracker.dto;

import oto.movietracker.entities.WatchlistItem;
import oto.movietracker.entities.enums.WatchStatus;

import java.time.Instant;
import java.util.UUID;

/** A title in a list. {@code finishedAt} is null if the title is not completed. */
public record ItemResponse(
        UUID id,
        MediaSummary media,
        WatchStatus status,
        Integer currentSeason,
        Integer currentEpisode,
        String note,
        Instant addedAt,
        Instant finishedAt
) {

    public static ItemResponse from(WatchlistItem item) {
        return new ItemResponse(item.getId(), MediaSummary.from(item.getMedia()), item.getStatus(),
                item.getCurrentSeason(), item.getCurrentEpisode(), item.getNote(), item.getAddedAt(),
                item.getFinishedAt());
    }
}
