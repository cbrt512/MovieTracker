package oto.movietracker.controllers;

import graphql.introspection.IntrospectionQuery;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.Genre;
import oto.movietracker.entities.Media;
import oto.movietracker.entities.Movie;
import oto.movietracker.entities.Review;
import oto.movietracker.entities.Season;
import oto.movietracker.entities.Series;
import oto.movietracker.entities.User;
import oto.movietracker.entities.Watchlist;
import oto.movietracker.entities.enums.AiringStatus;
import oto.movietracker.entities.enums.ReviewStatus;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.repositories.GenreRepository;
import oto.movietracker.repositories.MediaRepository;
import oto.movietracker.repositories.ReviewRepository;
import oto.movietracker.repositories.WatchlistRepository;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GraphQlTest extends AbstractIntegrationTest {

    private static final String ADD_REVIEW = """
            mutation($id: ID!, $input: ReviewInput!) {
              addReview(mediaId: $id, input: $input) { id authorName rating title body createdAt }
            }""";

    private static final String FULL_PAGE = """
            { mediaList(size: 50) {
                title genres { name } communityRating { average count } reviews { authorName }
                ... on Series { seasons { seasonNumber } }
            } }""";

    @Autowired
    private MediaRepository mediaRepository;

    @Autowired
    private GenreRepository genreRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private WatchlistRepository watchlistRepository;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private JsonMapper jsonMapper;

    private User user;
    private String token;
    private Genre genre;
    private Movie movie;
    private Series series;

    @BeforeEach
    void createData() throws Exception {
        user = createUser(Role.USER);
        token = bearer(user);
        genre = genreRepository.save(new Genre("Crime"));
        movie = new Movie("Heat");
        movie.setReleaseDate(LocalDate.of(1995, 12, 15));
        movie.setRuntimeMinutes(170);
        movie.getGenres().add(genre);
        movie = mediaRepository.save(movie);
        series = new Series("The Wire", AiringStatus.ENDED);
        series.addSeason(new Season(2, 12));
        series.addSeason(new Season(1, 13));
        series = mediaRepository.save(series);
    }

    @AfterEach
    void deleteData() {
        mediaRepository.deleteAll();
        genreRepository.delete(genre);
    }

    // Queries

    @Test
    void mediaGivesTheFieldsOfItsType() throws Exception {
        String query = """
                query($id: ID!) { media(id: $id) {
                  __typename id title releaseDate genres { name } communityRating { average count } reviews { id }
                  ... on Movie { runtimeMinutes }
                  ... on Series { airingStatus seasons { seasonNumber episodeCount } }
                } }""";

        send(query, Map.of("id", movie.getId()))
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.media.__typename", is("Movie")))
                .andExpect(jsonPath("$.data.media.id", is(movie.getId().toString())))
                .andExpect(jsonPath("$.data.media.releaseDate", is("1995-12-15")))
                .andExpect(jsonPath("$.data.media.genres[*].name", contains("Crime")))
                .andExpect(jsonPath("$.data.media.communityRating.average", nullValue()))
                .andExpect(jsonPath("$.data.media.communityRating.count", is(0)))
                .andExpect(jsonPath("$.data.media.reviews", hasSize(0)))
                .andExpect(jsonPath("$.data.media.runtimeMinutes", is(170)));
        send(query, Map.of("id", series.getId()))
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.media.__typename", is("Series")))
                .andExpect(jsonPath("$.data.media.airingStatus", is("ENDED")))
                .andExpect(jsonPath("$.data.media.seasons[*].seasonNumber", contains(1, 2)));
    }

    @Test
    void mediaListFiltersSortsAndPages() throws Exception {
        send("{ mediaList { title } }")
                .andExpect(jsonPath("$.data.mediaList[*].title", contains("Heat", "The Wire")));
        send("{ mediaList(type: SERIES) { title } }")
                .andExpect(jsonPath("$.data.mediaList[*].title", contains("The Wire")));
        send("{ mediaList(title: \"hea\") { title } }")
                .andExpect(jsonPath("$.data.mediaList[*].title", contains("Heat")));
        send("{ mediaList(page: 1, size: 1) { title } }")
                .andExpect(jsonPath("$.data.mediaList[*].title", contains("The Wire")));
    }

    @Test
    void aPageHasAtMost50Titles() throws Exception {
        for (int i = 0; i < 50; i++) {
            mediaRepository.save(new Movie("Movie " + i));
        }

        send("{ mediaList(size: 1000) { title } }").andExpect(jsonPath("$.data.mediaList", hasSize(50)));
    }

    /** The other title has reviews too: the limit counts for each title on its own. */
    @Test
    void reviewsAreTheTenNewestPublishedOfEachTitle() throws Exception {
        saveReview(movie, 1);
        for (int rating = 1; rating <= 10; rating++) {
            saveReview(movie, rating);
        }
        Review hidden = saveReview(movie, 1);
        hidden.moderate(ReviewStatus.HIDDEN, "Tells the end");
        reviewRepository.save(hidden);
        saveReview(series, 7);

        send("{ mediaList { communityRating { count } reviews { rating } } }")
                .andExpect(jsonPath("$.data.mediaList[0].communityRating.count", is(11)))
                .andExpect(jsonPath("$.data.mediaList[0].reviews[*].rating",
                        contains(10, 9, 8, 7, 6, 5, 4, 3, 2, 1)))
                .andExpect(jsonPath("$.data.mediaList[1].reviews[*].rating", contains(7)));
    }

    @Test
    void theNumberOfSqlQueriesDoesNotGrowWithThePage() throws Exception {
        saveReview(movie, 8);
        saveReview(series, 8);
        long queriesForTwoTitles = countSqlQueries(FULL_PAGE);
        for (int i = 0; i < 10; i++) {
            Series other = new Series("Series " + i, AiringStatus.RUNNING);
            other.addSeason(new Season(1, 10));
            other.getGenres().add(genre);
            saveReview(mediaRepository.save(other), 5);
        }

        assertEquals(queriesForTwoTitles, countSqlQueries(FULL_PAGE));
    }

    @Test
    void aQueryWithVeryManyFieldsIsRefused() throws Exception {
        // 3 fields each: 66 copies are 198 fields, 67 are 201
        send(copiesOf("myWatchlists { id name }", 66)).andExpect(jsonPath("$.errors").doesNotExist());
        expectTooComplex(send(copiesOf("myWatchlists { id name }", 67)));
    }

    /** A list costs 40 and not 1, so a few lists are allowed, but not a hundred. */
    @Test
    void aQueryWithManyListsIsRefused() throws Exception {
        // 41 each, because of the id: 4 copies cost 164, 5 cost 205
        send(copiesOf("mediaList(size: 50) { id }", 4)).andExpect(jsonPath("$.errors").doesNotExist());
        expectTooComplex(send(copiesOf("mediaList(size: 50) { id }", 5)));
        // The size does not count
        expectTooComplex(send(copiesOf("mediaList(size: 1) { id }", 5)));
    }

    /** Postman sends this query to show the schema. */
    @Test
    void theSchemaCanStillBeRead() throws Exception {
        send(IntrospectionQuery.INTROSPECTION_QUERY)
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.__schema.queryType.name", is("Query")));
    }

    @Test
    void myWatchlistsAreOnlyMine() throws Exception {
        saveWatchlist(user, "My private list", false);
        saveWatchlist(user, "My public list", true);
        User other = createUser(Role.USER);
        saveWatchlist(other, "Private list of another", false);
        saveWatchlist(other, "Public list of another", true);

        send("{ myWatchlists { id name description isPublic itemCount } }")
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.myWatchlists[*].name",
                        containsInAnyOrder("My private list", "My public list")))
                .andExpect(jsonPath("$.data.myWatchlists[*].isPublic", containsInAnyOrder(false, true)));
    }

    // Mutation

    @Test
    void aUserAddsOneReview() throws Exception {
        Map<String, Object> variables =
                Map.of("id", movie.getId(), "input", Map.of("rating", 9, "title", "Great", "body", "Al Pacino"));

        send(ADD_REVIEW, variables)
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.addReview.authorName", is(user.getDisplayName())))
                .andExpect(jsonPath("$.data.addReview.rating", is(9)))
                .andExpect(jsonPath("$.data.addReview.title", is("Great")));
        expectError(send(ADD_REVIEW, variables), "BAD_REQUEST", "already reviewed");
        assertEquals(1, reviewRepository.count());
    }

    @Test
    void aReviewFollowsTheSameRulesAsInRest() throws Exception {
        expectError(send(ADD_REVIEW, Map.of("id", movie.getId(), "input", Map.of("rating", 11))),
                "BAD_REQUEST", "rating");
        expectError(send(ADD_REVIEW,
                        Map.of("id", movie.getId(), "input", Map.of("rating", 5, "title", "x".repeat(101)))),
                "BAD_REQUEST", "title");
        expectError(send(ADD_REVIEW, Map.of("id", UUID.randomUUID(), "input", Map.of("rating", 5))),
                "NOT_FOUND", "Title not found");
        assertEquals(0, reviewRepository.count());
    }

    // Errors and security

    @Test
    void unknownTitleGivesNotFound() throws Exception {
        expectError(send("query($id: ID!) { media(id: $id) { title } }", Map.of("id", UUID.randomUUID())),
                "NOT_FOUND", "Title not found");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{ media(id: \"abc\") { title } }",
            "{ mediaList(page: -1) { title } }",
            "{ mediaList(size: 0) { title } }",
            "{ mediaList(page: 2147483647, size: 50) { title } }",
            "{ mediaList(title: \"\\u0000\") { title } }"})
    void wrongArgumentsGiveBadRequest(String query) throws Exception {
        expectError(send(query), "BAD_REQUEST", "");
    }

    @ParameterizedTest
    @CsvSource({"{ users { email } }, users", "{ mediaList { reviews { media { id } } } }, media"})
    void fieldsOutsideTheSchemaAreRefused(String query, String field) throws Exception {
        send(query).andExpect(jsonPath("$.errors[0].message", containsString("'" + field + "'")));
    }

    @Test
    void theUrlNeedsATokenOfAnActiveUser() throws Exception {
        mockMvc.perform(post("/graphql").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\": \"{ mediaList { title } }\"}"))
                .andExpect(status().isUnauthorized());

        user.setActive(false);
        userRepository.save(user);
        mockMvc.perform(post("/graphql").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\": \"{ mediaList { title } }\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aBrokenBodyOrAGetRequestIsRefused() throws Exception {
        mockMvc.perform(post("/graphql").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.path", is("/graphql")));
        mockMvc.perform(get("/graphql").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isMethodNotAllowed());
    }

    // Helpers

    private ResultActions send(String query) throws Exception {
        return send(query, Map.of());
    }

    /** Resolvers may run in other threads; then the answer comes in a second step, the async dispatch. */
    private ResultActions send(String query, Map<String, Object> variables) throws Exception {
        String json = jsonMapper.writeValueAsString(Map.of("query", query, "variables", variables));
        ResultActions result = mockMvc.perform(post("/graphql").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content(json));
        MvcResult mvcResult = result.andReturn();
        if (mvcResult.getRequest().isAsyncStarted()) {
            result = mockMvc.perform(asyncDispatch(mvcResult));
        }
        return result.andExpect(status().isOk());
    }

    private static void expectError(ResultActions result, String type, String messagePart) throws Exception {
        result.andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].extensions.classification", is(type)))
                .andExpect(jsonPath("$.errors[0].message", containsString(messagePart)))
                .andExpect(jsonPath("$.errors[0].message", not(containsString("INTERNAL"))));
    }

    /** Each review has its own author, because a user reviews a title only once. */
    private Review saveReview(Media media, int rating) {
        return reviewRepository.save(new Review(createUser(Role.USER), media, rating, null, null));
    }

    private void saveWatchlist(User owner, String name, boolean isPublic) {
        Watchlist watchlist = new Watchlist(owner, name);
        watchlist.setPublic(isPublic);
        watchlistRepository.save(watchlist);
    }

    private static void expectTooComplex(ResultActions result) throws Exception {
        result.andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].message", containsString("complexity exceeded")));
    }

    /** Aliases (a0, a1, ...) let one query ask for the same field many times. */
    private static String copiesOf(String field, int copies) {
        return IntStream.range(0, copies)
                .mapToObj(i -> "a" + i + ": " + field)
                .collect(Collectors.joining(" ", "{ ", " }"));
    }

    private long countSqlQueries(String query) throws Exception {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        try {
            send(query).andExpect(jsonPath("$.errors").doesNotExist());
            return statistics.getPrepareStatementCount();
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }
}
