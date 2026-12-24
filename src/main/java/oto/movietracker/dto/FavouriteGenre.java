package oto.movietracker.dto;

import java.util.UUID;

/** A genre with the number of its titles that the user rated 7 or more. */
public record FavouriteGenre(
        UUID id,
        String name,
        long likedTitles
) {
}
