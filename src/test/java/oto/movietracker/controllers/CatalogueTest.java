package oto.movietracker.controllers;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.ExternalRating;
import oto.movietracker.entities.Genre;
import oto.movietracker.entities.Movie;
import oto.movietracker.entities.enums.RatingSource;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.repositories.GenreRepository;
import oto.movietracker.repositories.MediaRepository;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** One title: create, read, change and delete movies and series. The search is in {@link MediaSearchTest}. */
class CatalogueTest extends AbstractIntegrationTest {

    private static final String NO_ID = "/" + UUID.randomUUID();

    @Autowired
    private MediaRepository mediaRepository;

    @Autowired
    private GenreRepository genreRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String token;
    private Genre crime;
    private Genre drama;

    @BeforeEach
    void createGenres() throws Exception {
        token = bearer(createUser(Role.ADMIN));
        crime = genreRepository.save(new Genre("Crime"));
        drama = genreRepository.save(new Genre("Drama"));
    }

    @AfterEach
    void deleteAll() {
        mediaRepository.deleteAll();
        genreRepository.deleteAll();
    }

    @Test
    void adminCreatesAMovieAndAGuestReadsIt() throws Exception {
        String answer = send(HttpMethod.POST, "/api/movies", """
                {"title": "Heat", "originalTitle": "Heat", "overview": "A thief and a detective.",
                 "releaseDate": "1995-12-15", "originalLanguage": "en", "posterUrl": "https://example.com/heat.jpg",
                 "imdbId": "tt0113277", "genreIds": ["%s", "%s"], "runtimeMinutes": 170, "boxOffice": 187436818.50}
                """.formatted(drama.getId(), crime.getId()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(answer, "$.id");

        mockMvc.perform(get("/api/media/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.type").value("MOVIE"))
                .andExpect(jsonPath("$.title").value("Heat"))
                .andExpect(jsonPath("$.originalTitle").value("Heat"))
                .andExpect(jsonPath("$.overview").value("A thief and a detective."))
                .andExpect(jsonPath("$.releaseDate").value("1995-12-15"))
                .andExpect(jsonPath("$.originalLanguage").value("en"))
                .andExpect(jsonPath("$.posterUrl").value("https://example.com/heat.jpg"))
                .andExpect(jsonPath("$.imdbId").value("tt0113277"))
                .andExpect(jsonPath("$.genres[*].name").value(contains("Crime", "Drama")))
                .andExpect(jsonPath("$.runtimeMinutes").value(170))
                .andExpect(jsonPath("$.boxOffice").value(187436818.50))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.externalDataUpdatedAt").isEmpty())
                .andExpect(jsonPath("$.criticRatings").isEmpty())
                .andExpect(jsonPath("$.seasons").doesNotExist());
    }

    @Test
    void locationOfANewTitleIsItsAddress() throws Exception {
        String location = send(HttpMethod.POST, "/api/series", series("Dark", "", season(1, 10)))
                .andExpect(status().isCreated())
                .andExpect(header().exists(HttpHeaders.LOCATION))
                .andReturn().getResponse().getHeader(HttpHeaders.LOCATION);

        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("SERIES"))
                .andExpect(jsonPath("$.title").value("Dark"))
                .andExpect(jsonPath("$.airingStatus").value("ENDED"))
                .andExpect(jsonPath("$.seasons[0].seasonNumber").value(1))
                .andExpect(jsonPath("$.seasons[0].episodeCount").value(10));
    }

    @Test
    void readingATitleShowsItsCriticScores() throws Exception {
        Movie movie = new Movie("Heat");
        movie.addExternalRating(new ExternalRating(RatingSource.IMDB, 83, "8.3/10"));
        mediaRepository.save(movie);

        mockMvc.perform(get("/api/media/" + movie.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.criticRatings[0].source").value("IMDB"))
                .andExpect(jsonPath("$.criticRatings[0].score").value(83))
                .andExpect(jsonPath("$.criticRatings[0].rawValue").value("8.3/10"));
    }

    /** PUT replaces the whole title: what the request leaves out becomes empty. Its own IMDb id is no conflict. */
    @Test
    void changingAMovieReplacesAllItsFields() throws Exception {
        String id = create("/api/movies", """
                {"title": "Heet", "overview": "Old", "imdbId": "tt0113277", "genreIds": ["%s"], "runtimeMinutes": 1}
                """.formatted(crime.getId()));

        send(HttpMethod.PUT, "/api/movies/" + id, """
                {"title": "Heat", "imdbId": "tt0113277", "genreIds": ["%s"], "boxOffice": 5}
                """.formatted(drama.getId())).andExpect(status().isOk());

        mockMvc.perform(get("/api/media/" + id))
                .andExpect(jsonPath("$.title").value("Heat"))
                .andExpect(jsonPath("$.overview").isEmpty())
                .andExpect(jsonPath("$.runtimeMinutes").isEmpty())
                .andExpect(jsonPath("$.boxOffice").value(5))
                .andExpect(jsonPath("$.genres[*].name").value("Drama"));
    }

    /** Season 1 keeps its row, season 2 goes, season 3 is new. */
    @Test
    void changingASeriesUpdatesTheSeasonsInTheirRows() throws Exception {
        String id = create("/api/series", series("Dark", "", season(1, 10), season(2, 8)));
        UUID firstSeason = seasonId(id, 1);

        send(HttpMethod.PUT, "/api/series/" + id, series("Dark", "", season(3, 8), season(1, 12)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seasons[*].seasonNumber").value(contains(1, 3)));

        mockMvc.perform(get("/api/media/" + id))
                .andExpect(jsonPath("$.seasons[*].seasonNumber").value(contains(1, 3)))
                .andExpect(jsonPath("$.seasons[*].episodeCount").value(contains(12, 8)));
        assertThat(seasonId(id, 1)).isEqualTo(firstSeason);
    }

    @Test
    void sameSeasonTwiceGives400() throws Exception {
        send(HttpMethod.POST, "/api/series", series("Dark", "", season(1, 10), season(1, 8)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Season 1 is there twice"));
        assertThat(mediaRepository.count()).isZero();
    }

    /** The IMDb id is unique for movies and series together. */
    @Test
    void takenImdbIdGives409() throws Exception {
        String imdbId = "\"imdbId\": \"tt0113277\",";
        create("/api/movies", "{%s \"title\": \"Heat\", \"genreIds\": []}".formatted(imdbId));
        String seriesId = create("/api/series", series("Dark", ""));

        send(HttpMethod.POST, "/api/series", series("Heat", imdbId)).andExpect(status().isConflict());
        send(HttpMethod.PUT, "/api/series/" + seriesId, series("Dark", imdbId)).andExpect(status().isConflict());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"genreIds\": []}",
            "{\"title\": \" \", \"genreIds\": []}",
            "{\"title\": \"Heat\"}",
            "{\"title\": \"Heat\", \"genreIds\": [null]}",
            "{\"title\": \"Heat\", \"genreIds\": [], \"imdbId\": \"113277\"}",
            "{\"title\": \"Heat\", \"genreIds\": [], \"posterUrl\": \"javascript:alert(1)\"}",
            "{\"title\": \"Heat\", \"genreIds\": [], \"originalLanguage\": \"English\"}",
            "{\"title\": \"Heat\", \"genreIds\": [], \"runtimeMinutes\": 0}",
            "{\"title\": \"Heat\", \"genreIds\": [], \"boxOffice\": -1}",
            "{\"title\": \"Heat\", \"genreIds\": [], \"releaseDate\": \"15/12/1995\"}"})
    void invalidMovieGives400(String body) throws Exception {
        send(HttpMethod.POST, "/api/movies", body).andExpect(status().isBadRequest());
    }

    @Test
    void invalidSeriesGives400() throws Exception {
        send(HttpMethod.POST, "/api/series", "{\"title\": \"Dark\", \"genreIds\": [], \"seasons\": []}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.airingStatus").isNotEmpty());
        send(HttpMethod.POST, "/api/series", series("Dark", "", season(0, -1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['seasons[0].seasonNumber']").isNotEmpty())
                .andExpect(jsonPath("$.errors['seasons[0].episodeCount']").isNotEmpty());
    }

    @Test
    void unknownIdsGive404() throws Exception {
        String movie = "{\"title\": \"Heat\", \"genreIds\": []}";
        String seriesId = create("/api/series", series("Dark", ""));

        mockMvc.perform(get("/api/media" + NO_ID)).andExpect(status().isNotFound());
        send(HttpMethod.DELETE, "/api/media" + NO_ID, "").andExpect(status().isNotFound());
        send(HttpMethod.PUT, "/api/movies" + NO_ID, movie).andExpect(status().isNotFound());
        send(HttpMethod.PUT, "/api/series" + NO_ID, series("Dark", "")).andExpect(status().isNotFound());
        // A series is not a movie
        send(HttpMethod.PUT, "/api/movies/" + seriesId, movie).andExpect(status().isNotFound());
        send(HttpMethod.POST, "/api/movies", "{\"title\": \"Heat\", \"genreIds\": [\"%s\"]}"
                .formatted(UUID.randomUUID())).andExpect(status().isNotFound());
    }

    @Test
    void deletingATitleKeepsItsGenres() throws Exception {
        String id = create("/api/movies", "{\"title\": \"Heat\", \"genreIds\": [\"%s\"]}".formatted(crime.getId()));

        mockMvc.perform(delete("/api/media/" + id).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/media/" + id)).andExpect(status().isNotFound());
        assertThat(genreRepository.existsById(crime.getId())).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"USER", "MODERATOR"})
    void onlyAdminsChangeTheCatalogue(Role role) throws Exception {
        token = bearer(createUser(role));
        assertChangesGive(403);
    }

    @Test
    void guestCannotChangeTheCatalogue() throws Exception {
        token = null;
        assertChangesGive(401);
    }

    private void assertChangesGive(int expectedStatus) throws Exception {
        String movie = "{\"title\": \"Heat\", \"genreIds\": []}";
        send(HttpMethod.POST, "/api/movies", movie).andExpect(status().is(expectedStatus));
        send(HttpMethod.PUT, "/api/movies" + NO_ID, movie).andExpect(status().is(expectedStatus));
        send(HttpMethod.POST, "/api/series", series("Dark", "")).andExpect(status().is(expectedStatus));
        send(HttpMethod.PUT, "/api/series" + NO_ID, series("Dark", "")).andExpect(status().is(expectedStatus));
        send(HttpMethod.DELETE, "/api/media" + NO_ID, "").andExpect(status().is(expectedStatus));
    }

    private ResultActions send(HttpMethod method, String url, String body) throws Exception {
        MockHttpServletRequestBuilder request = request(method, url)
                .contentType(MediaType.APPLICATION_JSON).content(body);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, token);
        }
        return mockMvc.perform(request);
    }

    /** Creates a title and gives its id. */
    private String create(String url, String body) throws Exception {
        String answer = send(HttpMethod.POST, url, body)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(answer, "$.id");
    }

    private static String series(String title, String otherFields, String... seasons) {
        return """
                {%s "title": "%s", "genreIds": [], "airingStatus": "ENDED", "seasons": [%s]}
                """.formatted(otherFields, title, String.join(",", seasons));
    }

    private static String season(int number, int episodes) {
        return "{\"seasonNumber\": %d, \"episodeCount\": %d}".formatted(number, episodes);
    }

    private UUID seasonId(String seriesId, int number) {
        return jdbcTemplate.queryForObject("select id from seasons where series_id = ? and season_number = ?",
                UUID.class, UUID.fromString(seriesId), number);
    }
}
