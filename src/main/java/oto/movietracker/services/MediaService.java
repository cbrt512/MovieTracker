package oto.movietracker.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import oto.movietracker.dto.CommunityRating;
import oto.movietracker.dto.CriticRating;
import oto.movietracker.dto.MediaRequest;
import oto.movietracker.dto.MediaResponse;
import oto.movietracker.dto.MediaSummary;
import oto.movietracker.dto.MovieResponse;
import oto.movietracker.dto.PageResponse;
import oto.movietracker.dto.SeasonRequest;
import oto.movietracker.dto.SeriesResponse;
import oto.movietracker.entities.ExternalRating;
import oto.movietracker.entities.Genre;
import oto.movietracker.entities.Media;
import oto.movietracker.entities.Movie;
import oto.movietracker.entities.Series;
import oto.movietracker.entities.enums.MediaType;
import oto.movietracker.entities.enums.RatingSource;
import oto.movietracker.exceptions.BadRequestException;
import oto.movietracker.exceptions.ConflictException;
import oto.movietracker.exceptions.NotFoundException;
import oto.movietracker.integrations.tmdb.TmdbGenre;
import oto.movietracker.integrations.tmdb.TmdbMovie;
import oto.movietracker.integrations.tmdb.TmdbSeason;
import oto.movietracker.integrations.tmdb.TmdbSeries;
import oto.movietracker.integrations.tmdb.TmdbTitle;
import oto.movietracker.integrations.tvmaze.TvMazeShow;
import oto.movietracker.repositories.GenreRepository;
import oto.movietracker.repositories.LikePattern;
import oto.movietracker.repositories.MediaRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * What is the same for all titles, and the saving of imported ones, which {@link ImportService} collects.
 * {@link MovieService} and {@link SeriesService} make and change titles by hand.
 */
@Service
public class MediaService {

    private static final List<String> SORT_FIELDS = List.of("title", "releaseDate", "createdAt");

    /** The same limit as {@code max-page-size} for REST. */
    private static final int MAX_PAGE_SIZE = 50;

    private final MediaRepository mediaRepository;
    private final GenreRepository genreRepository;
    private final ReviewService reviewService;

    public MediaService(MediaRepository mediaRepository, GenreRepository genreRepository,
                        ReviewService reviewService) {
        this.mediaRepository = mediaRepository;
        this.genreRepository = genreRepository;
        this.reviewService = reviewService;
    }

    /**
     * Every filter may be null. The transaction stays open for the mapping, which loads the genres:
     * one query for all titles of the page, because of {@code hibernate.default_batch_fetch_size}.
     */
    @Transactional(readOnly = true)
    public PageResponse<MediaSummary> search(MediaType type, String title, UUID genreId, LocalDate releasedFrom,
                                             LocalDate releasedTo, Pageable pageable) {
        return PageResponse.from(findTitles(type, title, genreId, releasedFrom, releasedTo, pageable)
                .map(MediaSummary::from));
    }

    /** For GraphQL: whole titles, by name. One query finds the community ratings of all titles of the page. */
    @Transactional(readOnly = true)
    public List<MediaResponse> searchDetails(MediaType type, String title, int page, int size) {
        if (page < 0 || size < 1) {
            throw new BadRequestException("page must be 0 or more, and size 1 or more");
        }
        Pageable pageable = PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE), Sort.by("title"));
        List<Media> titles = findTitles(type, title, null, null, null, pageable).getContent();
        Map<UUID, CommunityRating> ratings =
                reviewService.getCommunityRatings(titles.stream().map(Media::getId).toList());
        return titles.stream()
                .map(media -> toResponse(media, ratings.get(media.getId())))
                .toList();
    }

    private Page<Media> findTitles(MediaType type, String title, UUID genreId, LocalDate releasedFrom,
                                   LocalDate releasedTo, Pageable pageable) {
        return mediaRepository.search(classesOf(type), LikePattern.contains(title), genreId, releasedFrom, releasedTo,
                SortValidator.check(pageable, SORT_FIELDS));
    }

    @Transactional(readOnly = true)
    public MediaResponse getMedia(UUID id) {
        Media media = findMedia(id);
        return toResponse(media, communityRatingOf(media));
    }

    private static MediaResponse toResponse(Media media, CommunityRating communityRating) {
        return switch (media) {
            case Movie movie -> MovieResponse.from(movie, communityRating);
            case Series series -> SeriesResponse.from(series, communityRating);
            default -> throw new IllegalStateException("Unknown type of title: " + media.getClass());
        };
    }

    /** The title must be saved already: its id is needed to find the reviews. */
    MovieResponse toResponse(Movie movie) {
        return MovieResponse.from(movie, communityRatingOf(movie));
    }

    SeriesResponse toResponse(Series series) {
        return SeriesResponse.from(series, communityRatingOf(series));
    }

    private CommunityRating communityRatingOf(Media media) {
        return reviewService.getCommunityRatings(List.of(media.getId())).get(media.getId());
    }

    /**
     * The genres stay, only the links to them go. JPA deletes the seasons and critic scores (cascade), because the
     * title has a list of them. The database deletes the reviews, their reports and the watchlist items
     * ({@code ON DELETE CASCADE}), without loading them first.
     */
    @Transactional
    public void delete(UUID id) {
        mediaRepository.delete(findMedia(id));
    }

    /**
     * Saves a movie from TMDB: a new one if {@code id} is null, otherwise an update of that title.
     * If {@code ratings} is null, OMDb gave nothing and the old scores stay.
     */
    @Transactional
    public MovieResponse saveImported(UUID id, TmdbMovie tmdbMovie, List<CriticRating> ratings) {
        checkImportedImdbId(id, tmdbMovie.imdbId());
        Movie movie = id == null ? new Movie(tmdbMovie.title()) : (Movie) findMedia(id);
        copyImportedFields(tmdbMovie, movie, ratings);
        movie.setTmdbId(tmdbMovie.id());
        movie.setRuntimeMinutes(tmdbMovie.runtime());
        movie.setBoxOffice(tmdbMovie.revenue());
        return toResponse(mediaRepository.save(movie));
    }

    /** The same for a series. If {@code show} is null, TVmaze gave nothing: network and next episode stay. */
    @Transactional
    public SeriesResponse saveImported(UUID id, TmdbSeries tmdbSeries, List<CriticRating> ratings, TvMazeShow show) {
        checkImportedImdbId(id, tmdbSeries.imdbId());
        Series series = id == null
                ? new Series(tmdbSeries.title(), tmdbSeries.airingStatus())
                : (Series) findMedia(id);
        copyImportedFields(tmdbSeries, series, ratings);
        series.setTmdbId(tmdbSeries.id());
        series.setAiringStatus(tmdbSeries.airingStatus());
        SeriesService.updateSeasons(series, tmdbSeries.seasons().stream().map(MediaService::toSeasonRequest).toList());
        if (show != null) {
            TvMazeShow.Episode nextEpisode = show.nextEpisode();
            series.setTvmazeId(show.id());
            series.setNetwork(shorten(show.networkName(), 255));
            series.setNextEpisodeDate(nextEpisode == null ? null : nextEpisode.airdate());
            series.setNextEpisodeName(nextEpisode == null ? null : shorten(nextEpisode.name(), 255));
        }
        return toResponse(mediaRepository.save(series));
    }

    private void checkImportedImdbId(UUID id, String imdbId) {
        if (id == null) {
            checkNewImdbId(imdbId);
        } else {
            checkImdbIdOf(id, imdbId);
        }
    }

    /**
     * TMDB wins over changes made by hand, but a saved IMDb id stays if TMDB has none.
     * The texts of TMDB can be longer than our columns.
     */
    private void copyImportedFields(TmdbTitle title, Media media, List<CriticRating> ratings) {
        Set<Genre> genres = findOrCreateGenres(title.genres());
        media.setTitle(shorten(title.title(), 200));
        media.setOriginalTitle(shorten(title.originalTitle(), 255));
        media.setOverview(title.overview());
        media.setReleaseDate(title.releaseDate());
        media.setOriginalLanguage(title.originalLanguage());
        media.setPosterUrl(title.posterUrl());
        if (title.imdbId() != null) {
            media.setImdbId(title.imdbId());
        }
        media.setExternalDataUpdatedAt(Instant.now());
        updateGenres(media, genres);
        if (ratings != null) {
            updateRatings(media, ratings);
        }
    }

    /** In order of name, or two imports at once could each wait for a genre of the other. */
    private Set<Genre> findOrCreateGenres(List<TmdbGenre> tmdbGenres) {
        List<String> names = tmdbGenres.stream()
                .map(TmdbGenre::name)
                .filter(Objects::nonNull)
                .map(name -> shorten(name, 50))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
        Set<Genre> genres = new HashSet<>();
        for (String name : names) {
            genres.add(findOrCreateGenre(name));
        }
        return genres;
    }

    /**
     * By the TMDB name first, because an admin can rename a genre. Another import can add the same new genre in the
     * same moment, so a missing genre is inserted only if it is still missing, then searched again in the same way.
     */
    private Genre findOrCreateGenre(String tmdbName) {
        Genre genre = findGenre(tmdbName)
                .orElseGet(() -> {
                    genreRepository.insertIfMissing(tmdbName);
                    return findGenre(tmdbName).orElseThrow();
                });
        if (genre.getTmdbName() == null) {
            genre.setTmdbName(tmdbName);
        }
        return genre;
    }

    private Optional<Genre> findGenre(String tmdbName) {
        return genreRepository.findByTmdbNameIgnoreCase(tmdbName)
                .or(() -> genreRepository.findByNameIgnoreCase(tmdbName));
    }

    /** Like the seasons in {@link SeriesService}: change the score of a known source, add the new, remove the rest. */
    private static void updateRatings(Media media, List<CriticRating> ratings) {
        Map<RatingSource, CriticRating> ratingsBySource = new EnumMap<>(RatingSource.class);
        for (CriticRating rating : ratings) {
            ratingsBySource.put(rating.source(), rating);
        }
        for (ExternalRating oldRating : List.copyOf(media.getExternalRatings())) {
            CriticRating rating = ratingsBySource.remove(oldRating.getSource());
            if (rating == null) {
                media.removeExternalRating(oldRating);
            } else {
                oldRating.update(rating.score(), rating.rawValue());
            }
        }
        for (CriticRating rating : ratingsBySource.values()) {
            media.addExternalRating(new ExternalRating(rating.source(), rating.score(), rating.rawValue()));
        }
    }

    private static SeasonRequest toSeasonRequest(TmdbSeason season) {
        int episodeCount = season.episodeCount() == null ? 0 : season.episodeCount();
        return new SeasonRequest(season.seasonNumber(), shorten(season.name(), 255), episodeCount, season.airDate());
    }

    private static String shorten(String text, int maxLength) {
        return text == null || text.length() <= maxLength ? text : text.substring(0, maxLength);
    }

    /** If two requests at once pass this check, the unique column stops the second one, which also gives 409. */
    void checkNewImdbId(String imdbId) {
        if (imdbId != null && mediaRepository.existsByImdbId(imdbId)) {
            throw imdbIdTaken();
        }
    }

    /** For a change: the title's own IMDb id is no conflict. */
    void checkImdbIdOf(UUID id, String imdbId) {
        if (imdbId != null && mediaRepository.existsByImdbIdAndIdNot(imdbId, id)) {
            throw imdbIdTaken();
        }
    }

    /** Copies the fields that movies and series share. A field missing in the request becomes null. */
    void copyCommonFields(MediaRequest request, Media media) {
        Set<Genre> genres = findGenres(request.genreIds());
        media.setTitle(request.title());
        media.setOriginalTitle(request.originalTitle());
        media.setOverview(request.overview());
        media.setReleaseDate(request.releaseDate());
        media.setOriginalLanguage(request.originalLanguage());
        media.setPosterUrl(request.posterUrl());
        media.setImdbId(request.imdbId());
        updateGenres(media, genres);
    }

    /** Changes the set and does not replace it: Hibernate then writes only the rows that differ. */
    private static void updateGenres(Media media, Set<Genre> genres) {
        media.getGenres().retainAll(genres);
        media.getGenres().addAll(genres);
    }

    private Set<Genre> findGenres(Set<UUID> ids) {
        Set<Genre> genres = Set.copyOf(genreRepository.findAllById(ids));
        if (genres.size() < ids.size()) {
            throw new NotFoundException("Genre not found");
        }
        return genres;
    }

    private Media findMedia(UUID id) {
        return mediaRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Title not found"));
    }

    private static List<Class<? extends Media>> classesOf(MediaType type) {
        return switch (type) {
            case null -> List.of(Movie.class, Series.class);
            case MOVIE -> List.of(Movie.class);
            case SERIES -> List.of(Series.class);
        };
    }

    private static ConflictException imdbIdTaken() {
        return new ConflictException("Another title already has this IMDb id");
    }
}
