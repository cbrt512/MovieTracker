package oto.movietracker.dto;

import oto.movietracker.entities.Genre;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public record GenreResponse(
        UUID id,
        String name
) {
    public static GenreResponse from(Genre genre) {
        return new GenreResponse(genre.getId(), genre.getName());
    }

    /** The genres of a title, by name: a Set has no order of its own. */
    public static List<GenreResponse> fromAll(Collection<Genre> genres) {
        return genres.stream()
                .map(GenreResponse::from)
                .sorted(Comparator.comparing(GenreResponse::name))
                .toList();
    }
}
