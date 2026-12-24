package oto.movietracker.dto;

import java.util.UUID;

/** One row of the recommendation query. */
public record RecommendationRow(
        UUID mediaId,
        long matchScore,
        Double criticScore
) {
}
