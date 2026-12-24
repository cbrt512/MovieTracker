package oto.movietracker.repositories;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.ExternalRating;
import oto.movietracker.entities.Genre;
import oto.movietracker.entities.Media;
import oto.movietracker.entities.Movie;
import oto.movietracker.entities.Season;
import oto.movietracker.entities.Series;
import oto.movietracker.entities.enums.AiringStatus;
import oto.movietracker.entities.enums.RatingSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Each save and each read is its own transaction, so the objects really come from the database. */
class MediaRepositoryTest extends AbstractIntegrationTest {

    @Autowired
    private MediaRepository mediaRepository;

    @Autowired
    private GenreRepository genreRepository;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Genre genre;

    @BeforeEach
    void createGenre() {
        genre = genreRepository.save(new Genre("genre-" + UUID.randomUUID()));
    }

    @AfterEach
    void deleteAll() {
        mediaRepository.deleteAll();
        genreRepository.delete(genre);
    }

    @Test
    void savedMovieComesBackAsAMovie() {
        Movie movie = new Movie("The Matrix");
        movie.setReleaseDate(LocalDate.of(1999, 3, 31));
        movie.setOverview("x".repeat(3000));
        movie.setRuntimeMinutes(136);
        movie.setBoxOffice(new BigDecimal("467841735.50"));
        movie.getGenres().add(genre);
        movie.addExternalRating(new ExternalRating(RatingSource.METACRITIC, 73, "73/100"));
        UUID id = mediaRepository.save(movie).getId();

        transaction.executeWithoutResult(tx -> {
            Media found = mediaRepository.findById(id).orElseThrow();
            assertThat(found).isInstanceOf(Movie.class);
            Movie foundMovie = (Movie) found;
            assertThat(foundMovie.getTitle()).isEqualTo("The Matrix");
            assertThat(foundMovie.getReleaseDate()).isEqualTo(LocalDate.of(1999, 3, 31));
            assertThat(foundMovie.getOverview()).hasSize(3000);
            assertThat(foundMovie.getRuntimeMinutes()).isEqualTo(136);
            assertThat(foundMovie.getBoxOffice()).isEqualByComparingTo("467841735.50");
            assertThat(foundMovie.getCreatedAt()).isNotNull();
            assertThat(foundMovie.getGenres()).extracting(Genre::getName).containsExactly(genre.getName());
            assertThat(foundMovie.getExternalRatings()).singleElement().satisfies(rating -> {
                assertThat(rating.getSource()).isEqualTo(RatingSource.METACRITIC);
                assertThat(rating.getScore()).isEqualTo(73);
                assertThat(rating.getRawValue()).isEqualTo("73/100");
                assertThat(rating.getFetchedAt()).isNotNull();
            });
        });
    }

    @Test
    void savedSeriesComesBackWithItsSeasonsInOrder() {
        Series series = new Series("Severance", AiringStatus.RUNNING);
        series.setNetwork("Apple TV");
        series.setNextEpisodeDate(LocalDate.of(2027, 1, 15));
        series.addSeason(new Season(2, 10));
        series.addSeason(new Season(1, 9));
        UUID id = mediaRepository.save(series).getId();

        transaction.executeWithoutResult(tx -> {
            Media found = mediaRepository.findById(id).orElseThrow();
            assertThat(found).isInstanceOf(Series.class);
            Series foundSeries = (Series) found;
            assertThat(foundSeries.getAiringStatus()).isEqualTo(AiringStatus.RUNNING);
            assertThat(foundSeries.getNetwork()).isEqualTo("Apple TV");
            assertThat(foundSeries.getNextEpisodeDate()).isEqualTo(LocalDate.of(2027, 1, 15));
            assertThat(foundSeries.getSeasons()).extracting(Season::getSeasonNumber).containsExactly(1, 2);
            assertThat(foundSeries.getSeasons()).extracting(Season::getEpisodeCount).containsExactly(9, 10);
        });
    }

    @Test
    void childrenTakenOutOfTheirListAreDeleted() {
        Series series = new Series("Dark", AiringStatus.ENDED);
        series.addSeason(new Season(1, 10));
        series.addSeason(new Season(2, 8));
        series.addExternalRating(new ExternalRating(RatingSource.IMDB, 87, "8.7/10"));
        UUID id = mediaRepository.save(series).getId();

        transaction.executeWithoutResult(tx -> {
            Series found = (Series) mediaRepository.findById(id).orElseThrow();
            found.removeSeason(found.getSeasons().getFirst());
            found.removeExternalRating(found.getExternalRatings().getFirst());
        });

        assertThat(countRows("seasons", "series_id", id)).isEqualTo(1);
        assertThat(countRows("external_ratings", "media_id", id)).isZero();
    }

    @Test
    void deletingATitleDeletesItsChildrenButNotTheGenre() {
        Series series = new Series("Dark", AiringStatus.ENDED);
        series.addSeason(new Season(1, 10));
        series.addExternalRating(new ExternalRating(RatingSource.IMDB, 87, "8.7/10"));
        series.getGenres().add(genre);
        UUID id = mediaRepository.save(series).getId();

        mediaRepository.deleteById(id);

        assertThat(countRows("media", "id", id)).isZero();
        assertThat(countRows("series", "id", id)).isZero();
        assertThat(countRows("seasons", "series_id", id)).isZero();
        assertThat(countRows("external_ratings", "media_id", id)).isZero();
        assertThat(countRows("media_genres", "media_id", id)).isZero();
        assertThat(genreRepository.existsById(genre.getId())).isTrue();
    }

    @Test
    void imdbIdIsUniqueForMoviesAndSeriesTogether() {
        Movie movie = new Movie("One");
        movie.setImdbId("tt0000001");
        mediaRepository.save(movie);
        Series series = new Series("Two", AiringStatus.UNKNOWN);
        series.setImdbId("tt0000001");

        assertRefused(series);
    }

    @Test
    void tmdbIdIsUniqueOnlyWithinOneType() {
        Movie movie = new Movie("One");
        movie.setTmdbId(42);
        mediaRepository.save(movie);
        Series series = new Series("Two", AiringStatus.UNKNOWN);
        series.setTmdbId(42);
        mediaRepository.save(series);
        Movie sameNumber = new Movie("Three");
        sameNumber.setTmdbId(42);

        assertRefused(sameNumber);
    }

    @Test
    void seasonNumberIsUniqueInASeries() {
        Series series = new Series("Dark", AiringStatus.ENDED);
        series.addSeason(new Season(1, 10));
        series.addSeason(new Season(1, 8));

        assertRefused(series);
    }

    @Test
    void sourceIsUniqueInATitle() {
        Movie movie = new Movie("One");
        movie.addExternalRating(new ExternalRating(RatingSource.IMDB, 87, "8.7/10"));
        movie.addExternalRating(new ExternalRating(RatingSource.IMDB, 88, "8.8/10"));

        assertRefused(movie);
    }

    /** Plain SQL goes around the Java checks, so this proves the CHECK constraint of the table. */
    @Test
    void databaseRefusesAScoreAbove100() {
        Movie movie = new Movie("One");
        movie.addExternalRating(new ExternalRating(RatingSource.IMDB, 87, "8.7/10"));
        UUID id = mediaRepository.save(movie).getId();

        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE external_ratings SET score = 101 WHERE media_id = ?", id))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void seriesNeedsAnAiringStatus() {
        assertRefused(new Series("Dark", null));
    }

    private void assertRefused(Media media) {
        assertThatThrownBy(() -> mediaRepository.saveAndFlush(media))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private int countRows(String table, String column, UUID id) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + column + " = ?",
                Integer.class, id);
    }
}
