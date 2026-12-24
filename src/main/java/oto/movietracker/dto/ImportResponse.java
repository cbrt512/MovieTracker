package oto.movietracker.dto;

import java.util.List;

/** The saved title. {@code warnings} says what is missing because OMDb or TVmaze did not give it; normally empty. */
public record ImportResponse(
        MediaResponse media,
        List<String> warnings
) {
}
