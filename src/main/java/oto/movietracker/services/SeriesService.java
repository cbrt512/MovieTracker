package oto.movietracker.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import oto.movietracker.dto.SeasonRequest;
import oto.movietracker.dto.SeriesRequest;
import oto.movietracker.dto.SeriesResponse;
import oto.movietracker.entities.Season;
import oto.movietracker.entities.Series;
import oto.movietracker.exceptions.BadRequestException;
import oto.movietracker.exceptions.NotFoundException;
import oto.movietracker.repositories.SeriesRepository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class SeriesService {

    private final SeriesRepository seriesRepository;
    private final MediaService mediaService;

    public SeriesService(SeriesRepository seriesRepository, MediaService mediaService) {
        this.seriesRepository = seriesRepository;
        this.mediaService = mediaService;
    }

    @Transactional
    public SeriesResponse create(SeriesRequest request) {
        mediaService.checkNewImdbId(request.imdbId());
        Series series = new Series(request.title(), request.airingStatus());
        copyFields(request, series);
        return mediaService.toResponse(seriesRepository.save(series));
    }

    @Transactional
    public SeriesResponse update(UUID id, SeriesRequest request) {
        Series series = seriesRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Series not found"));
        mediaService.checkImdbIdOf(id, request.imdbId());
        copyFields(request, series);
        return mediaService.toResponse(series);
    }

    private void copyFields(SeriesRequest request, Series series) {
        mediaService.copyCommonFields(request, series);
        series.setAiringStatus(request.airingStatus());
        series.setNetwork(request.network());
        series.setNextEpisodeDate(request.nextEpisodeDate());
        series.setNextEpisodeName(request.nextEpisodeName());
        updateSeasons(series, request.seasons());
    }

    /**
     * Makes the seasons equal to the request: a season number that exists is changed in its row, a new one is added,
     * one that is missing in the request is removed. Emptying the list and filling it again would fail: Hibernate
     * inserts the new rows before it deletes the old ones, and the table allows each number only once for a series.
     * An import does the same with the seasons of TMDB, see {@link MediaService}.
     */
    static void updateSeasons(Series series, List<SeasonRequest> requests) {
        Map<Integer, SeasonRequest> requestsByNumber = new HashMap<>();
        for (SeasonRequest request : requests) {
            if (requestsByNumber.put(request.seasonNumber(), request) != null) {
                throw new BadRequestException("Season " + request.seasonNumber() + " is there twice");
            }
        }
        // A copy of the list, because removeSeason changes the list itself
        for (Season season : List.copyOf(series.getSeasons())) {
            SeasonRequest request = requestsByNumber.remove(season.getSeasonNumber());
            if (request == null) {
                series.removeSeason(season);
            } else {
                copySeason(request, season);
            }
        }
        // What is left in the map has no row yet
        for (SeasonRequest request : requestsByNumber.values()) {
            Season season = new Season(request.seasonNumber(), request.episodeCount());
            copySeason(request, season);
            series.addSeason(season);
        }
    }

    private static void copySeason(SeasonRequest request, Season season) {
        season.setName(request.name());
        season.setEpisodeCount(request.episodeCount());
        season.setAirDate(request.airDate());
    }
}
