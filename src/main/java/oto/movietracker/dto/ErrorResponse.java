package oto.movietracker.dto;

import java.time.Instant;
import java.util.Map;

/** The body of every error answer. {@code errors} maps a field to its problem; it is empty when no field is to blame. */
public record ErrorResponse(
        String title,
        String message,
        int status,
        String path,
        Instant timestamp,
        Map<String, String> errors
) {
}
