package oto.movietracker.dto;

import oto.movietracker.entities.Season;

import java.time.LocalDate;

public record SeasonResponse(
        int seasonNumber,
        String name,
        int episodeCount,
        LocalDate airDate
) {
    public static SeasonResponse from(Season season) {
        return new SeasonResponse(season.getSeasonNumber(), season.getName(), season.getEpisodeCount(),
                season.getAirDate());
    }
}
