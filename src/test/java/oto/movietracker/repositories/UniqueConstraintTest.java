package oto.movietracker.repositories;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.Media;
import oto.movietracker.entities.Movie;
import oto.movietracker.entities.Review;
import oto.movietracker.entities.ReviewReport;
import oto.movietracker.entities.User;
import oto.movietracker.entities.Watchlist;
import oto.movietracker.entities.WatchlistItem;
import oto.movietracker.entities.enums.ReportReason;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.entities.enums.WatchStatus;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Here no service checks for duplicates first, so only the constraint in the database can refuse them. */
class UniqueConstraintTest extends AbstractIntegrationTest {

    @Autowired
    private MediaRepository mediaRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private ReviewReportRepository reportRepository;

    @Autowired
    private WatchlistRepository watchlistRepository;

    @Autowired
    private WatchlistItemRepository itemRepository;

    private User user;
    private Media movie;

    @BeforeEach
    void createUserAndMovie() {
        user = createUser(Role.USER);
        movie = mediaRepository.save(new Movie("Heat"));
    }

    @AfterEach
    void deleteMovies() {
        mediaRepository.deleteAll();
    }

    @Test
    void databaseRefusesASecondReviewOfTheSameTitle() {
        reviewRepository.saveAndFlush(new Review(user, movie, 8, "First", null));

        assertThatThrownBy(() -> reviewRepository.saveAndFlush(new Review(user, movie, 5, "Second", null)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_reviews_author_media");
    }

    @Test
    void databaseRefusesASecondReportOfTheSameReview() {
        Review review = reviewRepository.save(new Review(createUser(Role.USER), movie, 8, null, null));
        reportRepository.saveAndFlush(new ReviewReport(review, user, ReportReason.SPAM, null));

        assertThatThrownBy(() -> reportRepository.saveAndFlush(
                new ReviewReport(review, user, ReportReason.SPOILER, null)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_review_reports_review_reporter");
    }

    @Test
    void databaseRefusesASecondWatchlistWithTheSameName() {
        watchlistRepository.saveAndFlush(new Watchlist(user, "Crime"));

        assertThatThrownBy(() -> watchlistRepository.saveAndFlush(new Watchlist(user, "Crime")))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_watchlists_owner_name");
    }

    @Test
    void databaseRefusesTheSameTitleTwiceInAWatchlist() {
        Watchlist list = watchlistRepository.save(new Watchlist(user, "Crime"));
        itemRepository.saveAndFlush(new WatchlistItem(list, movie, WatchStatus.PLANNED, null));

        assertThatThrownBy(() -> itemRepository.saveAndFlush(
                new WatchlistItem(list, movie, WatchStatus.WATCHING, null)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_watchlist_items_watchlist_media");
    }
}
