package oto.movietracker.dto;

/** A title with its score from 0 to 100, made of the reviews (60%) and the critics (40%), or the one that exists. */
public record TopRatedTitle(
        MediaSummary media,
        double score,
        CommunityRating communityRating,
        Double criticScore
) {
}
