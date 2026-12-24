package oto.movietracker.controllers;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.dto.ModerationRequest;
import oto.movietracker.entities.Media;
import oto.movietracker.entities.Movie;
import oto.movietracker.entities.Review;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.ReviewStatus;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.repositories.MediaRepository;
import oto.movietracker.repositories.ReviewReportRepository;
import oto.movietracker.repositories.ReviewRepository;
import oto.movietracker.services.ModerationService;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Reviews, reports, moderation and the community rating. */
class ReviewTest extends AbstractIntegrationTest {

    private static final String HIDE = """
            {"status": "HIDDEN", "note": "Tells the end"}""";
    private static final String PUBLISH = """
            {"status": "PUBLISHED"}""";

    @Autowired
    private MediaRepository mediaRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private ReviewReportRepository reportRepository;

    @Autowired
    private ModerationService moderationService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private User author;
    private String authorToken;
    private String otherToken;
    private String moderatorToken;
    private String adminToken;
    private Media movie;
    private String movieReviews;

    @BeforeEach
    void createUsersAndTitle() throws Exception {
        author = createUser(Role.USER);
        authorToken = bearer(author);
        otherToken = bearer(createUser(Role.USER));
        moderatorToken = bearer(createUser(Role.MODERATOR));
        adminToken = bearer(createUser(Role.ADMIN));
        movie = mediaRepository.save(new Movie("Heat"));
        movieReviews = "/api/media/" + movie.getId() + "/reviews";
    }

    /** The database deletes the reviews and reports too. */
    @AfterEach
    void deleteTitles() {
        mediaRepository.deleteAll();
    }

    // Writing and reading

    @Test
    void authorWritesChangesAndDeletesAReview() throws Exception {
        String answer = send(HttpMethod.POST, movieReviews, authorToken, """
                {"rating": 9, "title": "Great", "body": "The bank scene!"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mediaTitle").value("Heat"))
                .andExpect(jsonPath("$.authorName").value(author.getDisplayName()))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andReturn().getResponse().getContentAsString();
        String review = "/api/reviews/" + JsonPath.read(answer, "$.id");

        send(HttpMethod.PUT, review, authorToken, """
                {"rating": 7}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating").value(7))
                .andExpect(jsonPath("$.title").value(nullValue()));
        assertThat(reviewRepository.findAll().getFirst().getRating()).isEqualTo(7);

        send(HttpMethod.DELETE, review, authorToken, null).andExpect(status().isNoContent());
        assertThat(reviewRepository.count()).isZero();
    }

    @Test
    void guestsReadReviewsWithoutPrivateData() throws Exception {
        createReview(authorToken, 8);

        send(HttpMethod.GET, movieReviews, null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].authorName").value(author.getDisplayName()))
                .andExpect(jsonPath("$.content[0].email").doesNotExist())
                .andExpect(jsonPath("$.content[0].moderationNote").doesNotExist());
    }

    @Test
    void reviewsCanBeFilteredSortedAndPaged() throws Exception {
        createReview(authorToken, 5);
        createReview(otherToken, 9);
        createReview(adminToken, 7);

        send(HttpMethod.GET, movieReviews + "?sort=rating,desc", null, null)
                .andExpect(jsonPath("$.content[*].rating", contains(9, 7, 5)));
        send(HttpMethod.GET, movieReviews + "?minRating=7&sort=rating,asc&size=1&page=1", null, null)
                .andExpect(jsonPath("$.content[*].rating", contains(9)))
                .andExpect(jsonPath("$.totalElements").value(2));
        send(HttpMethod.GET, movieReviews + "?sort=author.email", null, null).andExpect(status().isBadRequest());
        send(HttpMethod.GET, movieReviews + "?minRating=11", null, null).andExpect(status().isBadRequest());
    }

    @Test
    void aUserReviewsATitleOnce() throws Exception {
        createReview(authorToken, 8);

        send(HttpMethod.POST, movieReviews, authorToken, """
                {"rating": 3}""").andExpect(status().isConflict());
        createReview(otherToken, 3);
    }

    /** A half point must not become 7 silently. */
    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"rating\": 0}", "{\"rating\": 11}", "{\"rating\": 7.5}"})
    void wrongRatingGives400(String body) throws Exception {
        send(HttpMethod.POST, movieReviews, authorToken, body).andExpect(status().isBadRequest());
    }

    @Test
    void unknownTitleOrReviewGives404() throws Exception {
        String rating = """
                {"rating": 8}""";
        String unknownTitle = "/api/media/" + UUID.randomUUID() + "/reviews";
        String unknownReview = "/api/reviews/" + UUID.randomUUID();

        send(HttpMethod.GET, unknownTitle, null, null).andExpect(status().isNotFound());
        send(HttpMethod.POST, unknownTitle, authorToken, rating).andExpect(status().isNotFound());
        send(HttpMethod.PUT, unknownReview, authorToken, rating).andExpect(status().isNotFound());
        send(HttpMethod.DELETE, unknownReview, adminToken, null).andExpect(status().isNotFound());
        send(HttpMethod.GET, unknownReview + "/reports", moderatorToken, null).andExpect(status().isNotFound());
        send(HttpMethod.PATCH, unknownReview + "/status", moderatorToken, HIDE).andExpect(status().isNotFound());
    }

    // Who may do what

    @Test
    void onlyTheAuthorChangesAReviewAndOnlyHeOrAnAdminDeletesIt() throws Exception {
        String review = createReview(authorToken, 8);

        for (String token : new String[]{otherToken, moderatorToken}) {
            send(HttpMethod.PUT, review, token, """
                    {"rating": 1}""").andExpect(status().isNotFound());
            send(HttpMethod.DELETE, review, token, null).andExpect(status().isNotFound());
        }
        send(HttpMethod.PUT, review, adminToken, """
                {"rating": 1}""").andExpect(status().isNotFound());
        send(HttpMethod.DELETE, review, adminToken, null).andExpect(status().isNoContent());
    }

    @Test
    void withoutATokenOnlyReadingWorks() throws Exception {
        String review = createReview(authorToken, 8);

        send(HttpMethod.POST, movieReviews, null, "{}").andExpect(status().isUnauthorized());
        send(HttpMethod.PUT, review, null, "{}").andExpect(status().isUnauthorized());
        send(HttpMethod.DELETE, review, null, null).andExpect(status().isUnauthorized());
        send(HttpMethod.POST, review + "/reports", null, "{}").andExpect(status().isUnauthorized());
        send(HttpMethod.GET, "/api/users/me/reviews", null, null).andExpect(status().isUnauthorized());
        send(HttpMethod.GET, "/api/reviews", null, null).andExpect(status().isUnauthorized());
        send(HttpMethod.GET, "/api/reviews/reported", null, null).andExpect(status().isUnauthorized());
        send(HttpMethod.GET, review + "/reports", null, null).andExpect(status().isUnauthorized());
        send(HttpMethod.PATCH, review + "/status", null, HIDE).andExpect(status().isUnauthorized());
    }

    @Test
    void moderationIsForModeratorsAndAdmins() throws Exception {
        String review = createReview(authorToken, 8);

        send(HttpMethod.GET, "/api/reviews", otherToken, null).andExpect(status().isForbidden());
        send(HttpMethod.GET, "/api/reviews/reported", otherToken, null).andExpect(status().isForbidden());
        send(HttpMethod.GET, review + "/reports", otherToken, null).andExpect(status().isForbidden());
        send(HttpMethod.PATCH, review + "/status", otherToken, HIDE).andExpect(status().isForbidden());
        for (String token : new String[]{moderatorToken, adminToken}) {
            send(HttpMethod.GET, "/api/reviews", token, null).andExpect(status().isOk());
            send(HttpMethod.GET, "/api/reviews/reported", token, null).andExpect(status().isOk());
            send(HttpMethod.GET, review + "/reports", token, null).andExpect(status().isOk());
            send(HttpMethod.PATCH, review + "/status", token, HIDE).andExpect(status().isOk());
        }
    }

    // Hidden reviews

    @Test
    void hiddenReviewIsSeenOnlyByItsAuthorAndModerators() throws Exception {
        String review = createReview(authorToken, 8);
        send(HttpMethod.PATCH, review + "/status", moderatorToken, HIDE)
                .andExpect(jsonPath("$.status").value("HIDDEN"))
                .andExpect(jsonPath("$.authorName").value(author.getDisplayName()));

        send(HttpMethod.GET, movieReviews, null, null).andExpect(jsonPath("$.totalElements").value(0));
        send(HttpMethod.GET, "/api/users/me/reviews", otherToken, null)
                .andExpect(jsonPath("$.totalElements").value(0));
        send(HttpMethod.GET, "/api/users/me/reviews", authorToken, null)
                .andExpect(jsonPath("$.content[0].status").value("HIDDEN"))
                .andExpect(jsonPath("$.content[0].moderationNote").value("Tells the end"));
        send(HttpMethod.GET, "/api/reviews?status=HIDDEN", moderatorToken, null)
                .andExpect(jsonPath("$.totalElements").value(1));
        send(HttpMethod.GET, "/api/reviews?status=PUBLISHED", moderatorToken, null)
                .andExpect(jsonPath("$.totalElements").value(0));
        report(review, otherToken).andExpect(status().isNotFound());
    }

    /** The outer transaction is the author's: it reads the review before the moderator hides it, and saves after. */
    @Test
    void editingAtTheSameMomentDoesNotUndoTheDecisionOfAModerator() throws Exception {
        createReview(authorToken, 8);
        UUID id = reviewRepository.findAll().getFirst().getId();
        User otherModerator = createUser(Role.MODERATOR);
        TransactionTemplate authorTransaction = new TransactionTemplate(transactionManager);
        TransactionTemplate moderatorTransaction = new TransactionTemplate(transactionManager);
        moderatorTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        authorTransaction.executeWithoutResult(author -> {
            Review review = reviewRepository.findById(id).orElseThrow();
            moderatorTransaction.executeWithoutResult(moderator ->
                    moderationService.changeStatus(otherModerator, id,
                            new ModerationRequest(ReviewStatus.HIDDEN, "Tells the end")));
            review.edit(3, "New title", "New text");
        });

        Review saved = reviewRepository.findById(id).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(ReviewStatus.HIDDEN);
        assertThat(saved.getModerationNote()).isEqualTo("Tells the end");
        assertThat(saved.getRating()).isEqualTo(3);
    }

    @Test
    void authorCannotDeleteAHiddenReviewButAnAdminCan() throws Exception {
        String review = createReview(authorToken, 8);
        send(HttpMethod.PATCH, review + "/status", moderatorToken, HIDE).andExpect(status().isOk());

        send(HttpMethod.DELETE, review, authorToken, null).andExpect(status().isConflict());
        assertThat(reviewRepository.count()).isEqualTo(1);
        send(HttpMethod.DELETE, review, adminToken, null).andExpect(status().isNoContent());
    }

    @Test
    void aModeratorCannotDecideAboutHisOwnReviewButAnotherModeratorCan() throws Exception {
        String review = createReview(moderatorToken, 8);
        String anotherModeratorToken = bearer(createUser(Role.MODERATOR));

        send(HttpMethod.PATCH, review + "/status", anotherModeratorToken, HIDE).andExpect(status().isOk());
        send(HttpMethod.PATCH, review + "/status", moderatorToken, PUBLISH)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Another moderator must decide about your own review"));

        Review saved = reviewRepository.findAll().getFirst();
        assertThat(saved.getStatus()).isEqualTo(ReviewStatus.HIDDEN);
        assertThat(saved.getModerationNote()).isEqualTo("Tells the end");
        send(HttpMethod.PATCH, review + "/status", anotherModeratorToken, PUBLISH).andExpect(status().isOk());
    }

    @Test
    void anAdminDecidesAlsoAboutHisOwnReview() throws Exception {
        String review = createReview(adminToken, 8);

        send(HttpMethod.PATCH, review + "/status", adminToken, HIDE).andExpect(status().isOk());
        send(HttpMethod.PATCH, review + "/status", adminToken, PUBLISH)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
    }

    @Test
    void editingDoesNotPublishAHiddenReviewButAModeratorCan() throws Exception {
        String review = createReview(authorToken, 8);
        send(HttpMethod.PATCH, review + "/status", moderatorToken, HIDE).andExpect(status().isOk());

        send(HttpMethod.PUT, review, authorToken, """
                {"rating": 9, "body": "Without the end now"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("HIDDEN"));
        send(HttpMethod.PATCH, review + "/status", moderatorToken, PUBLISH)
                .andExpect(jsonPath("$.moderationNote").value(nullValue()));
        send(HttpMethod.GET, movieReviews, null, null).andExpect(jsonPath("$.totalElements").value(1));
    }

    // Reports

    @Test
    void aUserReportsAReviewOfSomebodyElseOnce() throws Exception {
        String review = createReview(authorToken, 8);

        report(review, authorToken).andExpect(status().isBadRequest());
        report(review, otherToken)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"));
        report(review, otherToken).andExpect(status().isConflict());
        send(HttpMethod.POST, review + "/reports", moderatorToken, """
                {"reason": "BORING"}""").andExpect(status().isBadRequest());
    }

    @Test
    void theMostReportedReviewIsFirstInTheQueue() throws Exception {
        String once = createReview(authorToken, 2);
        String twice = createReview(otherToken, 3);
        createReview(adminToken, 4);
        report(once, otherToken);
        report(twice, authorToken);
        report(twice, moderatorToken);

        send(HttpMethod.GET, "/api/reviews/reported", moderatorToken, null)
                .andExpect(jsonPath("$.content[*].openReports", contains(2, 1)))
                .andExpect(jsonPath("$.content[*].rating", contains(3, 2)))
                .andExpect(jsonPath("$.content[1].authorName").value(author.getDisplayName()));
        // Two reviews and not three reports
        send(HttpMethod.GET, "/api/reviews/reported?size=1", moderatorToken, null)
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(2));
        send(HttpMethod.GET, "/api/reviews/reported?sort=rating", moderatorToken, null)
                .andExpect(status().isBadRequest());
    }

    @Test
    void aDecisionClosesTheOpenReportsOfThatReviewOnly() throws Exception {
        String decided = createReview(authorToken, 2);
        String waiting = createReview(otherToken, 3);
        report(decided, otherToken);
        report(decided, adminToken);
        report(waiting, authorToken);

        // PUBLISHED again: the reports were not right, and they are closed too
        send(HttpMethod.PATCH, decided + "/status", moderatorToken, PUBLISH).andExpect(status().isOk());

        send(HttpMethod.GET, decided + "/reports", moderatorToken, null)
                .andExpect(jsonPath("$[*].status", contains("RESOLVED", "RESOLVED")))
                .andExpect(jsonPath("$[0].reason").value("SPOILER"));
        send(HttpMethod.GET, "/api/reviews/reported", moderatorToken, null)
                .andExpect(jsonPath("$.content[*].openReports", contains(1)))
                .andExpect(jsonPath("$.content[0].rating").value(3));
    }

    @Test
    void deletingAUserDeletesHisReviewsAndReports() throws Exception {
        String ownReview = createReview(authorToken, 2);
        String otherReview = createReview(otherToken, 3);
        report(ownReview, otherToken);
        report(otherReview, authorToken);

        userRepository.delete(author);

        assertThat(reviewRepository.findAll()).extracting("rating").containsExactly(3);
        assertThat(reportRepository.count()).isZero();
    }

    // Community rating

    @Test
    void communityRatingCountsOnlyPublishedReviews() throws Exception {
        String title = "/api/media/" + movie.getId();
        send(HttpMethod.GET, title, null, null)
                .andExpect(jsonPath("$.communityRating.average").value(nullValue()))
                .andExpect(jsonPath("$.communityRating.count").value(0));

        createReview(authorToken, 9);
        createReview(otherToken, 8);
        createReview(adminToken, 8);
        String hidden = createReview(moderatorToken, 1);
        send(HttpMethod.PATCH, hidden + "/status", adminToken, HIDE).andExpect(status().isOk());

        // 25 / 3 = 8.33
        send(HttpMethod.GET, title, null, null)
                .andExpect(jsonPath("$.communityRating.average").value(8.3))
                .andExpect(jsonPath("$.communityRating.count").value(3));
    }

    /** Gives the address of the new review. */
    private String createReview(String token, int rating) throws Exception {
        return send(HttpMethod.POST, movieReviews, token, """
                {"rating": %d}""".formatted(rating))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, startsWith("/api/reviews/")))
                .andReturn().getResponse().getHeader(HttpHeaders.LOCATION);
    }

    private ResultActions report(String review, String token) throws Exception {
        return send(HttpMethod.POST, review + "/reports", token, """
                {"reason": "SPOILER", "details": "The last sentence"}""");
    }

    /** Without a token if it is null. */
    private ResultActions send(HttpMethod method, String url, String token, String json) throws Exception {
        var builder = request(method, url);
        if (token != null) {
            builder.header("Authorization", token);
        }
        if (json != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mockMvc.perform(builder);
    }
}
