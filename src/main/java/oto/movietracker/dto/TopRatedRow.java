package oto.movietracker.dto;

import java.util.UUID;

/** One row of the top rated query. All averages are from 0 to 100; an average is null if there is nothing to count. */
public record TopRatedRow(
        UUID mediaId,
        Double communityScore,
        long reviewCount,
        Double criticScore,
        double score
) {
}
