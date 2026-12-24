package oto.movietracker.dto;

import java.time.LocalDate;
import java.util.UUID;

/** The next episode of a series that is in a list of the user. */
public record UpcomingEpisode(
        UUID seriesId,
        String seriesTitle,
        String posterUrl,
        String network,
        LocalDate episodeDate,
        String episodeName
) {
}
