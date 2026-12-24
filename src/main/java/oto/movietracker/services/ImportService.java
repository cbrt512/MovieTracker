package oto.movietracker.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import oto.movietracker.dto.CriticRating;
import oto.movietracker.dto.ExternalTitleResponse;
import oto.movietracker.dto.ImportRequest;
import oto.movietracker.dto.ImportResponse;
import oto.movietracker.dto.MediaResponse;
import oto.movietracker.entities.Media;
import oto.movietracker.entities.Movie;
import oto.movietracker.entities.Series;
import oto.movietracker.entities.enums.MediaType;
import oto.movietracker.exceptions.ConflictException;
import oto.movietracker.exceptions.ExternalServiceException;
import oto.movietracker.exceptions.ExternalServiceNotConfiguredException;
import oto.movietracker.exceptions.NotFoundException;
import oto.movietracker.integrations.omdb.OmdbClient;
import oto.movietracker.integrations.tmdb.TmdbClient;
import oto.movietracker.integrations.tmdb.TmdbMovie;
import oto.movietracker.integrations.tmdb.TmdbSearchResult;
import oto.movietracker.integrations.tmdb.TmdbSeries;
import oto.movietracker.integrations.tvmaze.TvMazeClient;
import oto.movietracker.integrations.tvmaze.TvMazeShow;
import oto.movietracker.repositories.MediaRepository;
import oto.movietracker.repositories.MovieRepository;
import oto.movietracker.repositories.SeriesRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Collects a title from the three APIs, then {@link MediaService} saves it. TMDB is essential; without OMDb or TVmaze
 * the title is saved all the same, with a warning.
 * Not {@code @Transactional} on purpose: a slow API would hold a database connection all that time.
 */
@Service
public class ImportService {

    private static final Logger log = LoggerFactory.getLogger(ImportService.class);

    private final TmdbClient tmdbClient;
    private final OmdbClient omdbClient;
    private final TvMazeClient tvMazeClient;
    private final MediaService mediaService;
    private final MediaRepository mediaRepository;
    private final MovieRepository movieRepository;
    private final SeriesRepository seriesRepository;

    public ImportService(TmdbClient tmdbClient, OmdbClient omdbClient, TvMazeClient tvMazeClient,
                         MediaService mediaService, MediaRepository mediaRepository,
                         MovieRepository movieRepository, SeriesRepository seriesRepository) {
        this.tmdbClient = tmdbClient;
        this.omdbClient = omdbClient;
        this.tvMazeClient = tvMazeClient;
        this.mediaService = mediaService;
        this.mediaRepository = mediaRepository;
        this.movieRepository = movieRepository;
        this.seriesRepository = seriesRepository;
    }

    /** {@code page} starts from 0, but TMDB counts from 1. */
    public List<ExternalTitleResponse> search(String query, MediaType type, int page) {
        List<TmdbSearchResult> results = callTmdb(() -> switch (type) {
            case MOVIE -> tmdbClient.searchMovies(query, page + 1);
            case SERIES -> tmdbClient.searchSeries(query, page + 1);
        });
        List<Integer> tmdbIds = results.stream().map(TmdbSearchResult::id).toList();
        Set<Integer> importedIds = switch (type) {
            case MOVIE -> movieRepository.findImportedTmdbIds(tmdbIds);
            case SERIES -> seriesRepository.findImportedTmdbIds(tmdbIds);
        };
        return results.stream()
                .map(result -> ExternalTitleResponse.from(result, type, importedIds.contains(result.id())))
                .toList();
    }

    /** If two requests at once pass this check, the unique column stops the second one, which also gives 409. */
    public ImportResponse importTitle(ImportRequest request) {
        boolean alreadyImported = switch (request.type()) {
            case MOVIE -> movieRepository.existsByTmdbId(request.tmdbId());
            case SERIES -> seriesRepository.existsByTmdbId(request.tmdbId());
        };
        if (alreadyImported) {
            throw new ConflictException("This title is already imported");
        }
        return fetchAndSave(null, null, request.type(), request.tmdbId());
    }

    /** Asks the APIs again for a title that came from TMDB. */
    public ImportResponse refresh(UUID id) {
        Media media = mediaRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Title not found"));
        Integer tmdbId = switch (media) {
            case Movie movie -> movie.getTmdbId();
            case Series series -> series.getTmdbId();
            case Media other -> throw new IllegalStateException("Unknown type of title: " + other.getClass());
        };
        if (tmdbId == null) {
            throw new ConflictException("This title was not imported, so there is nothing to refresh");
        }
        return fetchAndSave(id, media.getImdbId(), media.getType(), tmdbId);
    }

    /** {@code id} is null for a new title. {@code savedImdbId} is used if TMDB gives no IMDb id. */
    private ImportResponse fetchAndSave(UUID id, String savedImdbId, MediaType type, int tmdbId) {
        List<String> warnings = new ArrayList<>();
        MediaResponse media = switch (type) {
            case MOVIE -> {
                TmdbMovie movie = callTmdb(() -> tmdbClient.getMovie(tmdbId));
                String imdbId = movie.imdbId() == null ? savedImdbId : movie.imdbId();
                yield mediaService.saveImported(id, movie, fetchRatings(imdbId, warnings));
            }
            case SERIES -> {
                TmdbSeries series = callTmdb(() -> tmdbClient.getSeries(tmdbId));
                String imdbId = series.imdbId() == null ? savedImdbId : series.imdbId();
                yield mediaService.saveImported(id, series, fetchRatings(imdbId, warnings),
                        fetchShow(id, imdbId, warnings));
            }
        };
        return new ImportResponse(media, warnings);
    }

    private static <T> T callTmdb(Supplier<T> call) {
        try {
            return call.get();
        } catch (HttpClientErrorException.NotFound ex) {
            throw new NotFoundException("TMDB has no title with this id");
        } catch (RestClientException ex) {
            logFailure("TMDB", ex);
            throw new ExternalServiceException("TMDB did not answer as expected, try again later");
        }
    }

    /** Null, with a warning, if OMDb cannot give the scores. An empty list means that the title has none. */
    private List<CriticRating> fetchRatings(String imdbId, List<String> warnings) {
        if (imdbId == null) {
            warnings.add("Critic scores not received: TMDB has no IMDb id for this title");
            return null;
        }
        try {
            return omdbClient.getRatings(imdbId);
        } catch (ExternalServiceException | ExternalServiceNotConfiguredException ex) {
            // Our own messages, safe to show
            warnings.add("Critic scores not received: " + ex.getMessage());
        } catch (RestClientException ex) {
            logFailure("OMDb", ex);
            warnings.add("Critic scores not received: OMDb did not answer as expected");
        }
        return null;
    }

    /** Null, with a warning, if TVmaze cannot give the series or if another title already has its TVmaze id. */
    private TvMazeShow fetchShow(UUID id, String imdbId, List<String> warnings) {
        if (imdbId == null) {
            warnings.add("Network and next episode not received: TMDB has no IMDb id for this title");
            return null;
        }
        try {
            TvMazeShow show = tvMazeClient.getShow(tvMazeClient.findByImdbId(imdbId).id());
            Optional<Series> owner = seriesRepository.findByTvmazeId(show.id());
            if (owner.isEmpty() || owner.get().getId().equals(id)) {
                return show;
            }
            warnings.add("Network and next episode not received: another title already has this TVmaze series");
        } catch (HttpClientErrorException.NotFound ex) {
            warnings.add("Network and next episode not received: TVmaze does not know this series");
        } catch (ExternalServiceException ex) {
            warnings.add("Network and next episode not received: " + ex.getMessage());
        } catch (RestClientException ex) {
            logFailure("TVmaze", ex);
            warnings.add("Network and next episode not received: TVmaze did not answer as expected");
        }
        return null;
    }

    /** Never logs the exception or its message: they can contain the address, and the address contains the key. */
    private static void logFailure(String service, RestClientException ex) {
        String reason = switch (ex) {
            case RestClientResponseException response -> "status " + response.getStatusCode().value();
            case ResourceAccessException noAnswer -> "no connection or timeout";
            default -> "unreadable answer";
        };
        log.warn("{} failed: {}", service, reason);
    }
}
