package oto.movietracker.dto;

/** A title for the user. The more he likes its genres, the higher the match score. The critic score may be null. */
public record RecommendedTitle(
        MediaSummary media,
        long matchScore,
        Double criticScore
) {
}
