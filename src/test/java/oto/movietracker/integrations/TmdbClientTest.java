package oto.movietracker.integrations;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restclient.test.autoconfigure.RestClientTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import oto.movietracker.config.RestClientConfig;
import oto.movietracker.entities.enums.AiringStatus;
import oto.movietracker.integrations.tmdb.TmdbClient;
import oto.movietracker.integrations.tmdb.TmdbGenre;
import oto.movietracker.integrations.tmdb.TmdbMovie;
import oto.movietracker.integrations.tmdb.TmdbSearchResult;
import oto.movietracker.integrations.tmdb.TmdbSeason;
import oto.movietracker.integrations.tmdb.TmdbSeries;

import java.net.SocketTimeoutException;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** With an access token. The mock server answers in place of TMDB; {@code verify} checks the number of calls. */
@RestClientTest(components = TmdbClient.class, properties = {"tmdb.access-token=dummy-token", "tmdb.api-key=dummy-key"})
@Import(RestClientConfig.class)
@ActiveProfiles("test")
class TmdbClientTest {

    private static final String BASE = "http://localhost:1";

    @Autowired
    private TmdbClient client;

    @Autowired
    private MockRestServiceServer server;

    @AfterEach
    void everyExpectedCallWasMade() {
        server.verify();
    }

    @Test
    void movieIsReadAndTheTokenIsInTheHeader() {
        // requestTo compares the whole address: the API key is not in it
        server.expect(requestTo(BASE + "/movie/27205"))
                .andExpect(header("Authorization", "Bearer dummy-token"))
                .andRespond(json("""
                        {"id": 27205, "imdb_id": "tt1375666", "title": "Inception", "original_title": "Inception",
                         "overview": "A thief", "release_date": "2010-07-15", "original_language": "en",
                         "poster_path": "/abc.jpg", "runtime": 148, "revenue": 839030630, "budget": 160000000,
                         "genres": [{"id": 28, "name": "Action"}]}"""));

        TmdbMovie movie = client.getMovie(27205);

        assertThat(movie.id()).isEqualTo(27205);
        assertThat(movie.imdbId()).isEqualTo("tt1375666");
        assertThat(movie.originalTitle()).isEqualTo("Inception");
        assertThat(movie.releaseDate()).isEqualTo("2010-07-15");
        assertThat(movie.originalLanguage()).isEqualTo("en");
        assertThat(movie.posterUrl()).isEqualTo("https://image.tmdb.org/t/p/w500/abc.jpg");
        assertThat(movie.runtime()).isEqualTo(148);
        assertThat(movie.revenue()).isEqualByComparingTo("839030630");
        assertThat(movie.genres()).containsExactly(new TmdbGenre("Action"));
    }

    @Test
    void unknownValuesOfAMovieBecomeNull() {
        server.expect(requestTo(BASE + "/movie/1")).andRespond(json("""
                {"id": 1, "imdb_id": "", "title": "Unknown", "release_date": "", "poster_path": null,
                 "runtime": 0, "revenue": 0, "genres": []}"""));

        TmdbMovie movie = client.getMovie(1);

        assertThat(movie.imdbId()).isNull();
        assertThat(movie.releaseDate()).isNull();
        assertThat(movie.posterUrl()).isNull();
        assertThat(movie.runtime()).isNull();
        assertThat(movie.revenue()).isNull();
    }

    @Test
    void seriesHasItsImdbIdAndNoSpecials() {
        server.expect(requestTo(BASE + "/tv/1396?append_to_response=external_ids")).andRespond(json("""
                {"id": 1396, "name": "Breaking Bad", "original_name": "Breaking Bad", "first_air_date": "2008-01-20",
                 "status": "Ended", "genres": [{"id": 18, "name": "Drama"}],
                 "seasons": [{"season_number": 0, "name": "Specials", "episode_count": 9, "air_date": null},
                             {"season_number": 1, "name": "Season 1", "episode_count": 7, "air_date": "2008-01-20"}],
                 "external_ids": {"imdb_id": "tt0903747", "tvdb_id": 81189}}"""));

        TmdbSeries series = client.getSeries(1396);

        assertThat(series.name()).isEqualTo("Breaking Bad");
        assertThat(series.firstAirDate()).isEqualTo("2008-01-20");
        assertThat(series.imdbId()).isEqualTo("tt0903747");
        assertThat(series.airingStatus()).isEqualTo(AiringStatus.ENDED);
        assertThat(series.seasons())
                .containsExactly(new TmdbSeason(1, "Season 1", 7, LocalDate.of(2008, 1, 20)));
    }

    @ParameterizedTest
    @CsvSource({
            "Returning Series, RUNNING", "Ended, ENDED", "Canceled, CANCELED", "Planned, IN_DEVELOPMENT",
            "In Production, IN_DEVELOPMENT", "Pilot, IN_DEVELOPMENT", "Something new, UNKNOWN", ", UNKNOWN"
    })
    void statusOfASeriesBecomesOurs(String status, AiringStatus expected) {
        TmdbSeries series = new TmdbSeries(1, "Dark", null, null, null, null, null, status, null, null, null);

        assertThat(series.airingStatus()).isEqualTo(expected);
        assertThat(series.seasons()).isEmpty();
        assertThat(series.imdbId()).isNull();
    }

    @Test
    void searchReadsMoviesAndSeriesIntoTheSameRecord() {
        server.expect(requestTo(BASE + "/search/movie?query=tom%20%26%20jerry&page=2")).andRespond(json("""
                {"page": 2, "results": [{"id": 5, "title": "A film", "release_date": "", "overview": "Text"}]}"""));
        server.expect(requestTo(BASE + "/search/tv?query=dark&page=1")).andRespond(json("""
                {"page": 1, "results": [{"id": 6, "name": "Dark", "first_air_date": "2017-12-01", "overview": ""}]}"""));

        List<TmdbSearchResult> movies = client.searchMovies("tom & jerry", 2);
        List<TmdbSearchResult> series = client.searchSeries("dark", 1);

        assertThat(movies).containsExactly(new TmdbSearchResult(5, "A film", null, "Text"));
        assertThat(series).containsExactly(new TmdbSearchResult(6, "Dark", LocalDate.of(2017, 12, 1), ""));
    }

    @Test
    void unknownTitleIsNotRetried() {
        server.expect(times(1), requestTo(BASE + "/movie/404")).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> client.getMovie(404)).isInstanceOf(HttpClientErrorException.NotFound.class);
    }

    @Test
    void secondCallSucceedsAfterA503() {
        server.expect(requestTo(BASE + "/movie/1")).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(BASE + "/movie/1")).andRespond(json("{\"id\": 1, \"title\": \"Back\"}"));

        assertThat(client.getMovie(1).title()).isEqualTo("Back");
    }

    @Test
    void secondCallSucceedsAfterA429() {
        server.expect(requestTo(BASE + "/movie/1")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo(BASE + "/movie/1")).andRespond(json("{\"id\": 1, \"title\": \"Back\"}"));

        assertThat(client.getMovie(1).title()).isEqualTo("Back");
    }

    @Test
    void errorGoesOutAfterTwoCalls() {
        server.expect(times(2), requestTo(BASE + "/movie/1")).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> client.getMovie(1)).isInstanceOf(HttpServerErrorException.class);
    }

    @Test
    void timeoutGoesOutAfterTwoCalls() {
        server.expect(times(2), requestTo(BASE + "/movie/1")).andRespond(withException(new SocketTimeoutException()));

        assertThatThrownBy(() -> client.getMovie(1)).isInstanceOf(ResourceAccessException.class);
    }

    private static ResponseCreator json(String body) {
        return withSuccess(body, MediaType.APPLICATION_JSON);
    }
}
