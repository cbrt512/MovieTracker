package oto.movietracker.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import oto.movietracker.dto.CommunityRating;
import oto.movietracker.dto.MediaRating;
import oto.movietracker.dto.PageResponse;
import oto.movietracker.dto.ReportRequest;
import oto.movietracker.dto.ReportResponse;
import oto.movietracker.dto.ReviewDetailsResponse;
import oto.movietracker.dto.ReviewRequest;
import oto.movietracker.dto.ReviewResponse;
import oto.movietracker.entities.Media;
import oto.movietracker.entities.Review;
import oto.movietracker.entities.ReviewReport;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.ReviewStatus;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.exceptions.BadRequestException;
import oto.movietracker.exceptions.ConflictException;
import oto.movietracker.exceptions.NotFoundException;
import oto.movietracker.repositories.MediaRepository;
import oto.movietracker.repositories.ReviewReportRepository;
import oto.movietracker.repositories.ReviewRepository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The reviews and the reports of the users. What moderators do is in {@link ModerationService}. */
@Service
public class ReviewService {

    static final List<String> SORT_FIELDS = List.of("createdAt", "rating");

    private static final int NEWEST_REVIEWS = 10;

    private final ReviewRepository reviewRepository;
    private final ReviewReportRepository reportRepository;
    private final MediaRepository mediaRepository;

    public ReviewService(ReviewRepository reviewRepository, ReviewReportRepository reportRepository,
                         MediaRepository mediaRepository) {
        this.reviewRepository = reviewRepository;
        this.reportRepository = reportRepository;
        this.mediaRepository = mediaRepository;
    }

    /** Only the published reviews. Without {@code minRating} all of them, because 1 is the lowest rating. */
    @Transactional(readOnly = true)
    public PageResponse<ReviewResponse> getPublishedReviews(UUID mediaId, Integer minRating, Pageable pageable) {
        if (!mediaRepository.existsById(mediaId)) {
            throw titleNotFound();
        }
        Page<Review> reviews = reviewRepository.findByMediaIdAndStatusAndRatingGreaterThanEqual(mediaId,
                ReviewStatus.PUBLISHED, minRating == null ? 1 : minRating,
                SortValidator.check(pageable, SORT_FIELDS));
        return PageResponse.from(reviews.map(ReviewResponse::from));
    }

    @Transactional(readOnly = true)
    public PageResponse<ReviewDetailsResponse> getOwnReviews(UUID userId, Pageable pageable) {
        Page<Review> reviews = reviewRepository.findOwnReviews(userId, SortValidator.check(pageable, SORT_FIELDS));
        return PageResponse.from(reviews.map(ReviewDetailsResponse::from));
    }

    /** If two requests at once pass the check, the unique constraint stops the second one, which also gives 409. */
    @Transactional
    public ReviewDetailsResponse create(User author, UUID mediaId, ReviewRequest request) {
        Media media = mediaRepository.findById(mediaId).orElseThrow(ReviewService::titleNotFound);
        if (reviewRepository.existsByAuthorIdAndMediaId(author.getId(), mediaId)) {
            throw new ConflictException("You have already reviewed this title");
        }
        Review review = new Review(author, media, request.rating(), request.title(), request.body());
        return ReviewDetailsResponse.from(reviewRepository.save(review));
    }

    @Transactional
    public ReviewDetailsResponse update(UUID userId, UUID id, ReviewRequest request) {
        Review review = findOwn(userId, id);
        review.edit(request.rating(), request.title(), request.body());
        return ReviewDetailsResponse.from(review);
    }

    /**
     * The author deletes his own review, an admin any review. The database deletes the reports too.
     * The author cannot delete a hidden one: he could then write the same text again, and it would be public.
     */
    @Transactional
    public void delete(User user, UUID id) {
        Review review = user.getRole() == Role.ADMIN
                ? reviewRepository.findById(id).orElseThrow(() -> reviewNotFound(id))
                : findOwn(user.getId(), id);
        if (review.getStatus() == ReviewStatus.HIDDEN && user.getRole() != Role.ADMIN) {
            throw new ConflictException("A moderator has hidden this review, so you cannot delete it");
        }
        reviewRepository.delete(review);
    }

    /** A hidden review gives 404: users cannot see it, so they cannot report it. */
    @Transactional
    public ReportResponse report(User reporter, UUID id, ReportRequest request) {
        Review review = reviewRepository.findByIdAndStatus(id, ReviewStatus.PUBLISHED)
                .orElseThrow(() -> reviewNotFound(id));
        if (review.getAuthor().getId().equals(reporter.getId())) {
            throw new BadRequestException("You cannot report your own review");
        }
        if (reportRepository.existsByReviewIdAndReporterId(id, reporter.getId())) {
            throw new ConflictException("You have already reported this review");
        }
        ReviewReport report = new ReviewReport(review, reporter, request.reason(), request.details());
        return ReportResponse.from(reportRepository.save(report));
    }

    /** The community ratings of some titles, with one query for all. Every given id is in the map. */
    @Transactional(readOnly = true)
    public Map<UUID, CommunityRating> getCommunityRatings(Collection<UUID> mediaIds) {
        Map<UUID, CommunityRating> ratings = new HashMap<>();
        for (UUID mediaId : mediaIds) {
            ratings.put(mediaId, CommunityRating.NONE);
        }
        for (MediaRating row : reviewRepository.findRatings(mediaIds)) {
            double average = Math.round(row.average() * 10) / 10.0;
            ratings.put(row.mediaId(), new CommunityRating(average, row.count()));
        }
        return ratings;
    }

    /** For GraphQL: the newest published reviews of some titles, with two queries for all. Every id is in the map. */
    @Transactional(readOnly = true)
    public Map<UUID, List<ReviewResponse>> getNewestReviews(Collection<UUID> mediaIds) {
        Map<UUID, List<ReviewResponse>> reviewsByTitle = new HashMap<>();
        for (UUID mediaId : mediaIds) {
            reviewsByTitle.put(mediaId, new ArrayList<>());
        }
        List<UUID> newestIds = reviewRepository.findNewestIds(mediaIds, NEWEST_REVIEWS);
        for (Review review : reviewRepository.findWithAuthors(newestIds)) {
            reviewsByTitle.get(review.getMedia().getId()).add(ReviewResponse.from(review));
        }
        return reviewsByTitle;
    }

    private Review findOwn(UUID userId, UUID id) {
        return reviewRepository.findByIdAndAuthorId(id, userId)
                .orElseThrow(() -> new NotFoundException("You have no review with id " + id));
    }

    static NotFoundException reviewNotFound(UUID id) {
        return new NotFoundException("There is no review with id " + id);
    }

    private static NotFoundException titleNotFound() {
        return new NotFoundException("Title not found");
    }
}
