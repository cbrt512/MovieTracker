package oto.movietracker.dto;

/** How many items the bulk update has changed. */
public record BulkStatusResponse(
        int updated
) {
}
