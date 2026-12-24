package oto.movietracker.dto;

import java.util.UUID;

/** One line of the genre list. The query makes it directly, without loading the titles. */
public record GenreWithCount(
        UUID id,
        String name,
        long mediaCount
) {
}
