package oto.movietracker.controllers;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.ExternalRating;
import oto.movietracker.entities.Genre;
import oto.movietracker.entities.Media;
import oto.movietracker.entities.Movie;
import oto.movietracker.entities.Review;
import oto.movietracker.entities.Series;
import oto.movietracker.entities.User;
import oto.movietracker.entities.Watchlist;
import oto.movietracker.entities.WatchlistItem;
import oto.movietracker.entities.enums.AiringStatus;
import oto.movietracker.entities.enums.RatingSource;
import oto.movietracker.entities.enums.ReviewStatus;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.entities.enums.WatchStatus;
import oto.movietracker.repositories.GenreRepository;
import oto.movietracker.repositories.MediaRepository;
import oto.movietracker.repositories.ReviewRepository;
import oto.movietracker.repositories.WatchlistItemRepository;
import oto.movietracker.repositories.WatchlistRepository;

import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The insight queries on a few titles. The expected numbers are computed by hand in the comments. */
class InsightTest extends AbstractIntegrationTest {

    private static final String TOP_RATED = "/api/media/top-rated";
    private static final String STATS = "/api/users/me/stats";
    private static final String RECOMMENDATIONS = "/api/users/me/recommendations";
    private static final String UPCOMING = "/api/users/me/upcoming-episodes";

    @Autowired
    private MediaRepository mediaRepository;

    @Autowired
    private GenreRepository genreRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private WatchlistRepository watchlistRepository;

    @Autowired
    private WatchlistItemRepository itemRepository;

    private User user;
    private User other;
    private String userToken;
    private Genre action;
    private Genre comedy;
    private Genre drama;

    @BeforeEach
    void createUsersAndGenres() throws Exception {
        user = createUser(Role.USER);
        other = createUser(Role.USER);
        userToken = bearer(user);
        action = genreRepository.save(new Genre("Insight action"));
        comedy = genreRepository.save(new Genre("Insight comedy"));
        drama = genreRepository.save(new Genre("Insight drama"));
    }

    /** The database deletes the reviews and list items too. */
    @AfterEach
    void deleteTitlesAndGenres() {
        mediaRepository.deleteAll();
        genreRepository.deleteAll(List.of(action, comedy, drama));
    }

    // Top rated

    /**
     * Heat: reviews 8 and 9, so 85; critics 70, 80 and 90, so 80; score 0.6 * 85 + 0.4 * 80 = 83.
     * Ran: one review of 9, no critics: 90.
     * Up: reviews 4 (published) and 10 (hidden), so 40; critics 100; score 0.6 * 40 + 0.4 * 100 = 64.
     * Dark: a series with one critic score, 95. Solo: nothing, so it is never there.
     */
    private void saveRatedTitles() {
        Media heat = movie("Heat", 170, action, drama);
        Media ran = movie("Ran", 162, drama);
        Media up = movie("Up", 96, comedy);
        Media dark = series("Dark", null, drama);
        movie("Solo", 135, action);
        criticScores(heat, 70, 80, 90);
        criticScores(up, 100);
        criticScores(dark, 95);
        review(user, heat, 8);
        review(other, heat, 9);
        review(user, ran, 9);
        review(user, up, 4);
        Review hidden = new Review(other, up, 10, null, null);
        hidden.moderate(ReviewStatus.HIDDEN, "Advertising");
        reviewRepository.save(hidden);
    }

    @Test
    void topRatedMixesReviewsAndCritics() throws Exception {
        saveRatedTitles();

        mockMvc.perform(get(TOP_RATED))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].media.title", contains("Ran", "Heat", "Up")))
                .andExpect(jsonPath("$[*].score", contains(90.0, 83.0, 64.0)))
                .andExpect(jsonPath("$[0].criticScore", nullValue()))
                .andExpect(jsonPath("$[1].communityRating.average").value(8.5))
                .andExpect(jsonPath("$[1].communityRating.count").value(2))
                .andExpect(jsonPath("$[1].criticScore").value(80.0))
                .andExpect(jsonPath("$[1].media.type").value("MOVIE"))
                .andExpect(jsonPath("$[1].media.genres[*].name", contains("Insight action", "Insight drama")))
                .andExpect(jsonPath("$[2].communityRating.count").value(1));
    }

    @Test
    void topRatedFiltersAloneAndTogether() throws Exception {
        saveRatedTitles();

        expectTopRated("?minReviews=0", "Dark", "Ran", "Heat", "Up");
        expectTopRated("?minReviews=2", "Heat");
        expectTopRated("?limit=1", "Ran");
        expectTopRated("?type=MOVIE", "Ran", "Heat", "Up");
        expectTopRated("?type=SERIES");
        expectTopRated("?genreId=" + comedy.getId(), "Up");
        expectTopRated("?type=SERIES&minReviews=0&limit=5&genreId=" + drama.getId(), "Dark");

        mockMvc.perform(get(TOP_RATED + "?type=SERIES&minReviews=0"))
                .andExpect(jsonPath("$[0].score").value(95.0))
                .andExpect(jsonPath("$[0].communityRating.average", nullValue()))
                .andExpect(jsonPath("$[0].communityRating.count").value(0));
    }

    private void expectTopRated(String query, String... titles) throws Exception {
        mockMvc.perform(get(TOP_RATED + query))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].media.title", is(List.of(titles))));
    }

    // Statistics

    /**
     * Heat is completed in two lists (only two requests at once can do that) but counts once:
     * 2 completed titles, 170 + 162 = 332 minutes.
     * Ratings 9, 8 and 6: 23 / 3 = 7.67. Liked (7 or more): Heat (action, drama) and Ran (drama).
     */
    @Test
    void statsCountEachTitleOnce() throws Exception {
        Media heat = movie("Heat", 170, action, drama);
        Media ran = movie("Ran", 162, drama);
        Media up = movie("Up", 96, comedy);
        Media dark = series("Dark", null, drama);
        Watchlist first = list(user, "First");
        Watchlist second = list(user, "Second");
        item(first, heat, WatchStatus.COMPLETED);
        item(second, heat, WatchStatus.COMPLETED);
        item(first, ran, WatchStatus.COMPLETED);
        item(first, dark, WatchStatus.WATCHING);
        item(second, up, WatchStatus.PLANNED);
        item(list(other, "Not mine"), up, WatchStatus.COMPLETED);
        review(user, heat, 9);
        review(user, ran, 8);
        review(user, up, 6);
        review(other, up, 10);

        getAsUser(STATS)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titlesByStatus.PLANNED").value(1))
                .andExpect(jsonPath("$.titlesByStatus.WATCHING").value(1))
                .andExpect(jsonPath("$.titlesByStatus.COMPLETED").value(2))
                .andExpect(jsonPath("$.titlesByStatus.DROPPED").value(0))
                .andExpect(jsonPath("$.movieMinutesWatched").value(332))
                .andExpect(jsonPath("$.averageRating").value(7.7))
                .andExpect(jsonPath("$.favouriteGenres[*].name", contains("Insight drama", "Insight action")))
                .andExpect(jsonPath("$.favouriteGenres[*].likedTitles", contains(2, 1)));
    }

    @Test
    void newUserHasEmptyInsights() throws Exception {
        movie("Heat", 170, action);

        getAsUser(STATS)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titlesByStatus.COMPLETED").value(0))
                .andExpect(jsonPath("$.movieMinutesWatched").value(0))
                .andExpect(jsonPath("$.averageRating", nullValue()))
                .andExpect(jsonPath("$.favouriteGenres", empty()));
        getAsUser(RECOMMENDATIONS).andExpect(status().isOk()).andExpect(jsonPath("$", empty()));
        getAsUser(UPCOMING).andExpect(status().isOk()).andExpect(jsonPath("$", empty()));
    }

    // Recommendations

    /**
     * Weights: Heat 9 gives action 3 and drama 3, Ran 8 gives drama 2 more. So action 3, drama 5.
     * Comedy has no weight, because Up got only 6.
     * Matches: Both 3 + 5 = 8, the dramas 5 (better critics first, without critics last), Speed 3.
     */
    @Test
    void recommendationsFollowTheLikedGenres() throws Exception {
        review(user, movie("Heat", 170, action, drama), 9);
        review(user, movie("Ran", 162, drama), 8);
        review(user, movie("Up", 96, comedy), 6);
        Media both = movie("Both", 100, action, drama);
        movie("A drama without critics", 100, drama);
        criticScores(movie("Drama with 60", 100, drama), 60);
        criticScores(series("Drama with 90", null, drama), 80, 100);
        movie("Speed", 116, action);
        Media funny = movie("Funny", 90, comedy);
        item(list(user, "Mine"), movie("Already in my list", 100, drama), WatchStatus.PLANNED);
        // What another user does changes nothing
        item(list(other, "Not mine"), both, WatchStatus.COMPLETED);
        review(other, funny, 10);

        getAsUser(RECOMMENDATIONS)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].media.title", contains("Both", "Drama with 90", "Drama with 60",
                        "A drama without critics", "Speed")))
                .andExpect(jsonPath("$[*].matchScore", contains(8, 5, 5, 5, 3)))
                .andExpect(jsonPath("$[0].criticScore", nullValue()))
                .andExpect(jsonPath("$[1].criticScore").value(90.0))
                .andExpect(jsonPath("$[1].media.type").value("SERIES"));
        getAsUser(RECOMMENDATIONS + "?limit=2")
                .andExpect(jsonPath("$[*].media.title", contains("Both", "Drama with 90")));
    }

    // Upcoming episodes

    @Test
    void upcomingEpisodesAreInTheRangeAndSorted() throws Exception {
        LocalDate today = LocalDate.now();
        Watchlist first = list(user, "First");
        Watchlist second = list(user, "Second");
        Media lastDay = series("Last day", today.plusDays(30));
        item(first, lastDay, WatchStatus.PLANNED);
        item(second, lastDay, WatchStatus.WATCHING);
        item(first, series("Today", today), WatchStatus.WATCHING);
        item(first, series("Too late", today.plusDays(31)), WatchStatus.WATCHING);
        item(first, series("Yesterday", today.minusDays(1)), WatchStatus.WATCHING);
        item(first, series("No date", null), WatchStatus.WATCHING);
        item(first, series("Dropped", today.plusDays(1)), WatchStatus.DROPPED);
        item(list(other, "Not mine"), series("Not in my lists", today.plusDays(1)), WatchStatus.WATCHING);

        getAsUser(UPCOMING)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].seriesTitle", contains("Today", "Last day")))
                .andExpect(jsonPath("$[0].episodeDate").value(today.toString()))
                .andExpect(jsonPath("$[0].episodeName").value("Next one"));
        getAsUser(UPCOMING + "?days=1").andExpect(jsonPath("$[*].seriesTitle", contains("Today")));
    }

    // Parameters and roles

    @ParameterizedTest
    @ValueSource(strings = {TOP_RATED + "?limit=0", TOP_RATED + "?limit=51", TOP_RATED + "?minReviews=-1",
            TOP_RATED + "?type=BOOK", RECOMMENDATIONS + "?limit=51", UPCOMING + "?days=0", UPCOMING + "?days=366"})
    void wrongParametersGive400(String url) throws Exception {
        getAsUser(url).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {STATS, RECOMMENDATIONS, UPCOMING})
    void ownInsightsNeedAToken(String url) throws Exception {
        mockMvc.perform(get(url)).andExpect(status().isUnauthorized());
    }

    // Helpers

    private ResultActions getAsUser(String url) throws Exception {
        return mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, userToken));
    }

    private Media movie(String title, int minutes, Genre... genres) {
        Movie movie = new Movie(title);
        movie.setRuntimeMinutes(minutes);
        movie.getGenres().addAll(List.of(genres));
        return mediaRepository.save(movie);
    }

    private Media series(String title, LocalDate nextEpisode, Genre... genres) {
        Series series = new Series(title, AiringStatus.RUNNING);
        series.setNextEpisodeDate(nextEpisode);
        series.setNextEpisodeName("Next one");
        series.getGenres().addAll(List.of(genres));
        return mediaRepository.save(series);
    }

    /** At most three scores, because each source gives one. */
    private void criticScores(Media media, int... scores) {
        for (int i = 0; i < scores.length; i++) {
            media.addExternalRating(new ExternalRating(RatingSource.values()[i], scores[i], scores[i] + "%"));
        }
        mediaRepository.save(media);
    }

    private void review(User author, Media media, int rating) {
        reviewRepository.save(new Review(author, media, rating, null, null));
    }

    private Watchlist list(User owner, String name) {
        return watchlistRepository.save(new Watchlist(owner, name));
    }

    private void item(Watchlist list, Media media, WatchStatus status) {
        itemRepository.save(new WatchlistItem(list, media, status, null));
    }
}
