package oto.movietracker.integrations.tvmaze;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDate;

/** A series on TVmaze. Only one of {@code network} (television) and {@code webChannel} (streaming) is normally filled. */
public record TvMazeShow(
        Integer id,
        Channel network,
        Channel webChannel,
        @JsonProperty("_embedded") Embedded embedded
) {
    public record Channel(String name) {
    }

    public record Episode(String name, LocalDate airdate) {
    }

    /** What we asked for with {@code embed}; missing if no next episode is planned. */
    public record Embedded(@JsonProperty("nextepisode") Episode nextEpisode) {
    }

    public String networkName() {
        if (network != null) {
            return network.name();
        }
        return webChannel == null ? null : webChannel.name();
    }

    /** Null if there is none. */
    public Episode nextEpisode() {
        return embedded == null ? null : embedded.nextEpisode();
    }
}
