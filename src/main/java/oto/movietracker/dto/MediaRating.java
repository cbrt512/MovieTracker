package oto.movietracker.dto;

import java.util.UUID;

/** One row of the query for the community ratings: which title, and its numbers. */
public record MediaRating(
        UUID mediaId,
        Double average,
        long count
) {
}
