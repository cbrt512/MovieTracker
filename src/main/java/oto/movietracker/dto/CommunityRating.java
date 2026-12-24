package oto.movietracker.dto;

/** The average of the published reviews of a title, from 1 to 10. It is null if there are none. */
public record CommunityRating(
        Double average,
        long count
) {
    public static final CommunityRating NONE = new CommunityRating(null, 0);
}
