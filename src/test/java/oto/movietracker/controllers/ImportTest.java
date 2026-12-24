package oto.movietracker.controllers;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.Genre;
import oto.movietracker.entities.Movie;
import oto.movietracker.entities.Series;
import oto.movietracker.entities.enums.AiringStatus;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.integrations.FakeApiServer;
import oto.movietracker.repositories.GenreRepository;
import oto.movietracker.repositories.MediaRepository;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Search, import and refresh, from our endpoint to the database. {@link FakeApiServer} plays the three APIs. */
@ExtendWith(OutputCaptureExtension.class)
class ImportTest extends AbstractIntegrationTest {

    private static final FakeApiServer APIS = new FakeApiServer();
    private static final String TMDB_KEY = "dummy-tmdb-key";
    private static final String OMDB_KEY = "dummy-omdb-key";

    @Autowired
    private MediaRepository mediaRepository;

    @Autowired
    private GenreRepository genreRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private String token;

    @DynamicPropertySource
    static void useTheFakeServer(DynamicPropertyRegistry registry) {
        registry.add("tmdb.base-url", () -> APIS.url() + "/tmdb");
        registry.add("omdb.base-url", () -> APIS.url() + "/omdb");
        registry.add("tvmaze.base-url", () -> APIS.url() + "/tvmaze");
        registry.add("tmdb.api-key", () -> TMDB_KEY);
        registry.add("omdb.api-key", () -> OMDB_KEY);
    }

    @BeforeEach
    void prepareAnswers() throws Exception {
        token = bearer(createUser(Role.ADMIN));
        APIS.answer("/tmdb/movie/603", 200, """
                {"id": 603, "imdb_id": "tt0133093", "title": "The Matrix", "original_title": "The Matrix",
                 "overview": "A hacker learns the truth.", "release_date": "1999-03-31", "original_language": "en",
                 "poster_path": "/matrix.jpg", "runtime": 136, "revenue": 463517383,
                 "genres": [{"id": 28, "name": "Action"}, {"id": 878, "name": "Science Fiction"}]}""");
        answerSeries("Returning Series", "{\"season_number\": 1, \"name\": \"Season 1\", \"episode_count\": 10}");
        APIS.answer("/tvmaze/lookup/shows", 200, "{\"id\": 169}");
        answerShow("{\"name\": \"The next one\", \"airdate\": \"2027-01-15\"}");
        answerRatings("{\"Source\": \"Internet Movie Database\", \"Value\": \"8.7/10\"}",
                "{\"Source\": \"Rotten Tomatoes\", \"Value\": \"83%\"}");
    }

    @AfterEach
    void deleteAll() {
        APIS.clear();
        mediaRepository.deleteAll();
        genreRepository.deleteAll();
    }

    @Test
    void searchSaysWhatIsAlreadyImported() throws Exception {
        importTitle(603, "MOVIE").andExpect(status().isCreated());
        APIS.answer("/tmdb/search/movie", 200, """
                {"results": [{"id": 603, "title": "The Matrix", "release_date": "1999-03-31", "overview": "A hacker."},
                             {"id": 604, "title": "The Matrix Reloaded", "release_date": ""}]}""");
        // TMDB can give a series the same number as a movie
        APIS.answer("/tmdb/search/tv", 200, "{\"results\": [{\"id\": 603, \"name\": \"Other\"}]}");

        search("MOVIE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].tmdbId").value(603))
                .andExpect(jsonPath("$[0].type").value("MOVIE"))
                .andExpect(jsonPath("$[0].title").value("The Matrix"))
                .andExpect(jsonPath("$[0].releaseDate").value("1999-03-31"))
                .andExpect(jsonPath("$[0].overview").value("A hacker."))
                .andExpect(jsonPath("$[*].alreadyImported").value(contains(true, false)));
        search("SERIES")
                .andExpect(jsonPath("$[0].title").value("Other"))
                .andExpect(jsonPath("$[0].alreadyImported").value(false));
    }

    @Test
    void importsAMovieWithItsScoresAndGenres() throws Exception {
        genreRepository.save(new Genre("action"));

        String location = importTitle(603, "MOVIE")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.warnings").isEmpty())
                .andReturn().getResponse().getHeader(HttpHeaders.LOCATION);

        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("MOVIE"))
                .andExpect(jsonPath("$.title").value("The Matrix"))
                .andExpect(jsonPath("$.releaseDate").value("1999-03-31"))
                .andExpect(jsonPath("$.imdbId").value("tt0133093"))
                .andExpect(jsonPath("$.posterUrl").value("https://image.tmdb.org/t/p/w500/matrix.jpg"))
                .andExpect(jsonPath("$.runtimeMinutes").value(136))
                .andExpect(jsonPath("$.boxOffice").value(463517383))
                .andExpect(jsonPath("$.externalDataUpdatedAt").isNotEmpty())
                // The genre that was there is used again, whatever the case
                .andExpect(jsonPath("$.genres[*].name").value(containsInAnyOrder("action", "Science Fiction")))
                .andExpect(jsonPath("$.criticRatings[?(@.source == 'IMDB')].score").value(87))
                .andExpect(jsonPath("$.criticRatings[?(@.source == 'ROTTEN_TOMATOES')].rawValue").value("83%"));
    }

    @Test
    void importsASeriesWithSeasonsAndNextEpisode() throws Exception {
        importTitle(1399, "SERIES")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.warnings").isEmpty())
                .andExpect(jsonPath("$.media.type").value("SERIES"))
                .andExpect(jsonPath("$.media.title").value("Silo"))
                .andExpect(jsonPath("$.media.airingStatus").value("RUNNING"))
                .andExpect(jsonPath("$.media.network").value("Apple TV"))
                .andExpect(jsonPath("$.media.nextEpisodeDate").value("2027-01-15"))
                .andExpect(jsonPath("$.media.nextEpisodeName").value("The next one"))
                .andExpect(jsonPath("$.media.seasons", hasSize(1)))
                .andExpect(jsonPath("$.media.seasons[0].episodeCount").value(10))
                .andExpect(jsonPath("$.media.criticRatings", hasSize(2)));
    }

    @Test
    void textsThatAreTooLongAreCut() throws Exception {
        APIS.answer("/tmdb/movie/7", 200, """
                {"id": 7, "title": "%s", "genres": [{"name": "%s"}]}""".formatted("t".repeat(201), "g".repeat(51)));

        importTitle(7, "MOVIE")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.media.title").value("t".repeat(200)))
                .andExpect(jsonPath("$.media.genres[0].name").value("g".repeat(50)))
                // Without an IMDb id we cannot ask OMDb
                .andExpect(jsonPath("$.warnings", hasSize(1)));
    }

    @Test
    void sameTitleCannotBeImportedTwice() throws Exception {
        importTitle(603, "MOVIE").andExpect(status().isCreated());

        importTitle(603, "MOVIE").andExpect(status().isConflict());

        assertThat(mediaRepository.count()).isEqualTo(1);
    }

    @Test
    void imdbIdOfATitleMadeByHandGives409() throws Exception {
        Movie movie = new Movie("The Matrix");
        movie.setImdbId("tt0133093");
        mediaRepository.save(movie);

        importTitle(603, "MOVIE").andExpect(status().isConflict());
    }

    @Test
    void withoutOmdbAndTvMazeTheTitleIsSavedWithWarnings() throws Exception {
        APIS.answer("/omdb/", 500, "{}");
        APIS.answer("/tvmaze/lookup/shows", 404, "null");

        importTitle(1399, "SERIES")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.warnings").value(contains(
                        containsString("OMDb did not answer"), containsString("TVmaze does not know"))))
                .andExpect(jsonPath("$.media.seasons", hasSize(1)))
                .andExpect(jsonPath("$.media.criticRatings").isEmpty());
    }

    @Test
    void answersOfOmdbAndTvMazeWithoutFieldsGiveWarnings() throws Exception {
        APIS.answer("/omdb/", 200, "{}");
        APIS.answer("/tvmaze/lookup/shows", 200, "{}");

        importTitle(1399, "SERIES")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.warnings").value(contains(
                        containsString("OMDb has no data"), containsString("TVmaze sent an answer without a series"))));
    }

    @Test
    void aTvMazeSeriesOfAnotherTitleGivesAWarning() throws Exception {
        Series other = new Series("Other", AiringStatus.RUNNING);
        other.setTvmazeId(169);
        mediaRepository.save(other);

        String id = importedId(1399, "SERIES");

        refresh(id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.warnings").value(contains(
                        containsString("another title already has this TVmaze series"))))
                .andExpect(jsonPath("$.media.network").isEmpty())
                .andExpect(jsonPath("$.media.seasons", hasSize(1)))
                .andExpect(jsonPath("$.media.criticRatings", hasSize(2)));
    }

    @Test
    void missingListsOfTmdbAreReadAsEmpty() throws Exception {
        APIS.answer("/tmdb/movie/603", 200, "{\"id\": 603, \"title\": \"The Matrix\"}");
        APIS.answer("/tmdb/search/movie", 200, "{}");

        importTitle(603, "MOVIE")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.media.genres").isEmpty());
        search("MOVIE").andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
    }

    /** The open transaction plays another import that has just added the same genre. */
    @Test
    void twoImportsCanAddTheSameGenreAtOnce() throws Exception {
        CompletableFuture<ResultActions> secondImport = transactionTemplate.execute(status -> {
            genreRepository.saveAndFlush(new Genre("Action"));
            CompletableFuture<ResultActions> started = CompletableFuture.supplyAsync(this::importMatrix);
            await().until(this::somebodyWaitsForALock);
            return started;
        });

        secondImport.get(10, TimeUnit.SECONDS)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.media.genres[*].name").value(containsInAnyOrder("Action", "Science Fiction")));
        assertThat(genreRepository.count()).isEqualTo(2);
    }

    /** The genre that stops the insert has the same TMDB name, but another name. */
    @Test
    void anImportFindsAGenreThatWasRenamedAtTheSameMoment() throws Exception {
        CompletableFuture<ResultActions> waitingImport = transactionTemplate.execute(status -> {
            Genre renamed = new Genre("Sci-Fi");
            renamed.setTmdbName("Science Fiction");
            genreRepository.saveAndFlush(renamed);
            CompletableFuture<ResultActions> started = CompletableFuture.supplyAsync(this::importMatrix);
            await().until(this::somebodyWaitsForALock);
            return started;
        });

        waitingImport.get(10, TimeUnit.SECONDS)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.media.genres[*].name").value(containsInAnyOrder("Action", "Sci-Fi")));
        assertThat(genreRepository.count()).isEqualTo(2);
    }

    /** The SQL update plays an admin who renames the genre after the import has read it. */
    @Test
    void savingTheTmdbNameDoesNotUndoARename() {
        genreRepository.save(new Genre("Science Fiction"));

        transactionTemplate.executeWithoutResult(status -> {
            Genre genre = genreRepository.findByNameIgnoreCase("Science Fiction").orElseThrow();
            jdbcTemplate.update("UPDATE genres SET name = 'Sci-Fi'");
            genre.setTmdbName("Science Fiction");
        });

        Genre saved = genreRepository.findByTmdbNameIgnoreCase("Science Fiction").orElseThrow();
        assertThat(saved.getName()).isEqualTo("Sci-Fi");
    }

    @Test
    void aRenamedGenreDoesNotComeBack() throws Exception {
        String id = importedId(603, "MOVIE");
        renameGenre("Science Fiction", "Sci-Fi").andExpect(status().isOk());

        refresh(id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.media.genres[*].name").value(containsInAnyOrder("Action", "Sci-Fi")));
        assertThat(genreRepository.count()).isEqualTo(2);

        mediaRepository.deleteAll();
        importTitle(603, "MOVIE")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.media.genres[*].name").value(containsInAnyOrder("Action", "Sci-Fi")));
        assertThat(genreRepository.count()).isEqualTo(2);
    }

    /** The first import finds the genre by its name and saves the TMDB name. */
    @Test
    void aGenreMadeByHandCanBeRenamedAfterAnImport() throws Exception {
        genreRepository.save(new Genre("science fiction"));
        String id = importedId(603, "MOVIE");
        renameGenre("science fiction", "Sci-Fi").andExpect(status().isOk());

        refresh(id)
                .andExpect(jsonPath("$.media.genres[*].name").value(containsInAnyOrder("Action", "Sci-Fi")));
        assertThat(genreRepository.count()).isEqualTo(2);
    }

    /** Genres from before the column tmdb_name have no value in it. */
    @Test
    void anOldImportedGenreCanBeRenamed() throws Exception {
        String id = importedId(603, "MOVIE");
        jdbcTemplate.update("UPDATE genres SET tmdb_name = NULL");
        renameGenre("Science Fiction", "Sci-Fi").andExpect(status().isOk());

        refresh(id)
                .andExpect(jsonPath("$.media.genres[*].name").value(containsInAnyOrder("Action", "Sci-Fi")));
        assertThat(genreRepository.count()).isEqualTo(2);
    }

    @Test
    void theTmdbNameOfAnotherGenreIsTaken() throws Exception {
        importTitle(603, "MOVIE").andExpect(status().isCreated());
        renameGenre("Science Fiction", "Sci-Fi").andExpect(status().isOk());

        send(post("/api/genres"), "{\"name\": \"science fiction\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This is the TMDB name of the genre 'Sci-Fi'"));
        renameGenre("Action", "Science Fiction").andExpect(status().isConflict());
        // Its own TMDB name is no conflict
        renameGenre("Sci-Fi", "Science Fiction").andExpect(status().isOk());
    }

    /** Both TMDB genres then belong to it, and it keeps its first TMDB name. */
    @Test
    void aGenreCanGetTheNameOfATmdbGenreThatIsNotImportedYet() throws Exception {
        String id = importedId(603, "MOVIE");
        renameGenre("Action", "Drama").andExpect(status().isOk());

        importTitle(1399, "SERIES")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.media.genres[*].name").value(contains("Drama")));
        refresh(id)
                .andExpect(jsonPath("$.media.genres[*].name").value(containsInAnyOrder("Drama", "Science Fiction")));
        assertThat(genreRepository.count()).isEqualTo(2);
    }

    @Test
    void withoutTmdbNothingIsSaved() throws Exception {
        APIS.answer("/tmdb/movie/603", 500, "{}");
        importTitle(603, "MOVIE").andExpect(status().isBadGateway());

        // 200 without a body or without the fields we need is no use either
        APIS.answer("/tmdb/movie/603", 200, "");
        importTitle(603, "MOVIE").andExpect(status().isBadGateway());
        APIS.answer("/tmdb/movie/603", 200, "{}");
        importTitle(603, "MOVIE").andExpect(status().isBadGateway());
        APIS.answer("/tmdb/tv/1399", 200, "{}");
        importTitle(1399, "SERIES").andExpect(status().isBadGateway());

        assertThat(mediaRepository.count()).isZero();
        assertThat(genreRepository.count()).isZero();
    }

    @Test
    void unknownTmdbIdGives404() throws Exception {
        importTitle(999, "MOVIE").andExpect(status().isNotFound());
    }

    /** Twice, because clearing and filling the lists again would break the unique constraints only now. */
    @Test
    void refreshUpdatesTheSameRows() throws Exception {
        String id = importedId(1399, "SERIES");
        List<UUID> oldRows = jdbcTemplate.queryForList(
                "SELECT id FROM seasons UNION SELECT id FROM external_ratings WHERE source = 'IMDB'", UUID.class);
        answerSeries("Ended", "{\"season_number\": 1, \"name\": \"First\", \"episode_count\": 12}",
                "{\"season_number\": 2, \"name\": \"Second\", \"episode_count\": null}");
        answerShow("null");
        answerRatings("{\"Source\": \"Internet Movie Database\", \"Value\": \"9.1/10\"}",
                "{\"Source\": \"Metacritic\", \"Value\": \"75/100\"}");

        refresh(id).andExpect(status().isOk());
        refresh(id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.warnings").isEmpty())
                .andExpect(jsonPath("$.media.id").value(id))
                .andExpect(jsonPath("$.media.airingStatus").value("ENDED"))
                .andExpect(jsonPath("$.media.nextEpisodeDate").isEmpty())
                .andExpect(jsonPath("$.media.seasons[*].name").value(contains("First", "Second")))
                .andExpect(jsonPath("$.media.seasons[*].episodeCount").value(contains(12, 0)))
                .andExpect(jsonPath("$.media.criticRatings[*].score").value(containsInAnyOrder(91, 75)));

        assertThat(jdbcTemplate.queryForList("SELECT id FROM seasons UNION SELECT id FROM external_ratings",
                UUID.class)).hasSize(4).containsAll(oldRows);
    }

    @Test
    void refreshKeepsTheOldDataOfAnApiThatFails() throws Exception {
        String id = importedId(1399, "SERIES");
        APIS.answer("/omdb/", 200, "{\"Response\": \"False\", \"Error\": \"Request limit reached!\"}");
        APIS.answer("/tvmaze/shows/169", 500, "{}");

        refresh(id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.warnings", hasSize(2)))
                .andExpect(jsonPath("$.media.criticRatings", hasSize(2)))
                .andExpect(jsonPath("$.media.network").value("Apple TV"))
                .andExpect(jsonPath("$.media.nextEpisodeDate").value("2027-01-15"));

        APIS.answer("/tmdb/tv/1399", 503, "{}");
        refresh(id).andExpect(status().isBadGateway());
        mockMvc.perform(get("/api/media/" + id)).andExpect(jsonPath("$.title").value("Silo"));
    }

    /** The saved id is also used to ask OMDb. */
    @Test
    void refreshKeepsTheImdbIdWhenTmdbHasNone() throws Exception {
        APIS.answer("/tmdb/movie/603", 200, "{\"id\": 603, \"title\": \"The Matrix\"}");
        String id = importedId(603, "MOVIE");
        send(put("/api/movies/" + id), "{\"title\": \"The Matrix\", \"genreIds\": [], \"imdbId\": \"tt0133093\"}")
                .andExpect(status().isOk());

        refresh(id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.warnings").isEmpty())
                .andExpect(jsonPath("$.media.imdbId").value("tt0133093"))
                .andExpect(jsonPath("$.media.criticRatings", hasSize(2)));
    }

    @Test
    void onlyAnImportedTitleCanBeRefreshed() throws Exception {
        Movie movie = mediaRepository.save(new Movie("Made by hand"));

        refresh(movie.getId().toString()).andExpect(status().isConflict());
        refresh(UUID.randomUUID().toString()).andExpect(status().isNotFound());
    }

    /** The keys are part of the addresses, and the messages of RestClient can contain the address. */
    @Test
    void keysAreNeverInLogsOrAnswers(CapturedOutput output) throws Exception {
        APIS.answer("/omdb/", 401, "{}");
        importTitle(603, "MOVIE")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.warnings", hasSize(1)));
        APIS.answer("/tmdb/search/movie", 401, "{}");
        String answer = search("MOVIE")
                .andExpect(status().isBadGateway())
                .andReturn().getResponse().getContentAsString();

        assertThat(output.getAll()).contains("OMDb failed: status 401", "TMDB failed: status 401");
        assertThat(output.getAll() + answer).doesNotContain(TMDB_KEY, OMDB_KEY, APIS.url());
    }

    @Test
    void requestMustBeValid() throws Exception {
        send(post("/api/media/imports"), "{\"tmdbId\": 0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.tmdbId").isNotEmpty())
                .andExpect(jsonPath("$.errors.type").isNotEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"type=MOVIE", "query=x", "query= &type=MOVIE", "query=x&type=BOOK",
            "query=x&type=MOVIE&page=-1", "query=x&type=MOVIE&page=500"})
    void searchParametersMustBeValid(String parameters) throws Exception {
        mockMvc.perform(get("/api/external-titles?" + parameters).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"USER", "MODERATOR"})
    void othersCannotImport(Role role) throws Exception {
        token = bearer(createUser(role));

        search("MOVIE").andExpect(status().isForbidden());
        importTitle(603, "MOVIE").andExpect(status().isForbidden());
        refresh(UUID.randomUUID().toString()).andExpect(status().isForbidden());
    }

    @Test
    void guestCannotImport() throws Exception {
        mockMvc.perform(get("/api/external-titles?query=x&type=MOVIE")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/media/imports").contentType(MediaType.APPLICATION_JSON)
                .content("{\"tmdbId\": 603, \"type\": \"MOVIE\"}")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/media/" + UUID.randomUUID() + "/external-data"))
                .andExpect(status().isUnauthorized());
    }

    // The answers of the APIs

    private static void answerSeries(String status, String... seasons) {
        APIS.answer("/tmdb/tv/1399", 200, """
                {"id": 1399, "name": "Silo", "original_name": "Silo", "first_air_date": "2023-05-05",
                 "status": "%s", "genres": [{"name": "Drama"}], "external_ids": {"imdb_id": "tt14688458"},
                 "seasons": [{"season_number": 0, "name": "Specials", "episode_count": 3}, %s]}
                """.formatted(status, String.join(", ", seasons)));
    }

    private static void answerShow(String nextEpisode) {
        APIS.answer("/tvmaze/shows/169", 200, """
                {"id": 169, "network": null, "webChannel": {"name": "Apple TV"}, "_embedded": {"nextepisode": %s}}
                """.formatted(nextEpisode));
    }

    private static void answerRatings(String... ratings) {
        APIS.answer("/omdb/", 200, "{\"Response\": \"True\", \"Ratings\": [%s]}".formatted(String.join(", ", ratings)));
    }

    // The requests to our application

    private String importedId(int tmdbId, String type) throws Exception {
        String answer = importTitle(tmdbId, type)
                .andExpect(status().isCreated())
                .andExpect(header().exists(HttpHeaders.LOCATION))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(answer, "$.media.id");
    }

    private ResultActions search(String type) throws Exception {
        return mockMvc.perform(get("/api/external-titles").param("query", "matrix").param("type", type)
                .header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions importTitle(int tmdbId, String type) throws Exception {
        return send(post("/api/media/imports"), "{\"tmdbId\": %d, \"type\": \"%s\"}".formatted(tmdbId, type));
    }

    /** For another thread, whose task cannot throw a checked exception. */
    private ResultActions importMatrix() {
        try {
            return importTitle(603, "MOVIE");
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private boolean somebodyWaitsForALock() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pg_locks WHERE NOT granted", Integer.class) > 0;
    }

    private ResultActions renameGenre(String oldName, String newName) throws Exception {
        UUID id = genreRepository.findByNameIgnoreCase(oldName).orElseThrow().getId();
        return send(put("/api/genres/" + id), "{\"name\": \"%s\"}".formatted(newName));
    }

    private ResultActions refresh(String id) throws Exception {
        return mockMvc.perform(put("/api/media/" + id + "/external-data").header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
