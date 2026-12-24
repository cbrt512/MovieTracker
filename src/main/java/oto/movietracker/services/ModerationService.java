package oto.movietracker.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import oto.movietracker.dto.ModerationRequest;
import oto.movietracker.dto.PageResponse;
import oto.movietracker.dto.ReportResponse;
import oto.movietracker.dto.ReportedReview;
import oto.movietracker.dto.ReviewDetailsResponse;
import oto.movietracker.entities.Review;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.ReviewStatus;
import oto.movietracker.entities.enums.Role;
import oto.movietracker.exceptions.ForbiddenException;
import oto.movietracker.repositories.ReviewReportRepository;
import oto.movietracker.repositories.ReviewRepository;

import java.util.List;
import java.util.UUID;

/** What moderators and admins do with the reviews of others. The controller checks the role. */
@Service
public class ModerationService {

    private final ReviewRepository reviewRepository;
    private final ReviewReportRepository reportRepository;

    public ModerationService(ReviewRepository reviewRepository, ReviewReportRepository reportRepository) {
        this.reviewRepository = reviewRepository;
        this.reportRepository = reportRepository;
    }

    /** All reviews, or those with one status. */
    @Transactional(readOnly = true)
    public PageResponse<ReviewDetailsResponse> getReviews(ReviewStatus status, Pageable pageable) {
        Page<Review> reviews = reviewRepository.findForModeration(status,
                SortValidator.check(pageable, ReviewService.SORT_FIELDS));
        return PageResponse.from(reviews.map(ReviewDetailsResponse::from));
    }

    /** The most reported reviews come first, so the client cannot choose another order. */
    public PageResponse<ReportedReview> getReportedReviews(Pageable pageable) {
        return PageResponse.from(reportRepository.findReportedReviews(SortValidator.checkUnsorted(pageable)));
    }

    /** Open and resolved ones, the oldest first. */
    @Transactional(readOnly = true)
    public List<ReportResponse> getReports(UUID reviewId) {
        if (!reviewRepository.existsById(reviewId)) {
            throw ReviewService.reviewNotFound(reviewId);
        }
        return reportRepository.findByReview(reviewId).stream().map(ReportResponse::from).toList();
    }

    /**
     * Hides a review or publishes it again. Either way the moderator has decided, so its open reports are closed.
     * A moderator cannot decide about his own review: he could publish what another moderator has hidden.
     * The query loads author and title at once: the bulk update detaches the review, and lazy loading would then fail.
     */
    @Transactional
    public ReviewDetailsResponse changeStatus(User moderator, UUID reviewId, ModerationRequest request) {
        Review review = reviewRepository.findWithAuthorAndMedia(reviewId)
                .orElseThrow(() -> ReviewService.reviewNotFound(reviewId));
        if (review.getAuthor().getId().equals(moderator.getId()) && moderator.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Another moderator must decide about your own review");
        }
        review.moderate(request.status(), request.note());
        reportRepository.resolveOpenReports(reviewId);
        return ReviewDetailsResponse.from(review);
    }
}
