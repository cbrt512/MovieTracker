package oto.movietracker.dto;

import java.util.UUID;

/** A whole title. {@code sealed}: these two records are the only ones, so it is always a movie or a series. */
public sealed interface MediaResponse permits MovieResponse, SeriesResponse {

    UUID id();
}
