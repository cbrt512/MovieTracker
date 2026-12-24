package oto.movietracker.controllers;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import oto.movietracker.dto.ModerationRequest;
import oto.movietracker.dto.PageResponse;
import oto.movietracker.dto.ReportRequest;
import oto.movietracker.dto.ReportResponse;
import oto.movietracker.dto.ReportedReview;
import oto.movietracker.dto.ReviewDetailsResponse;
import oto.movietracker.dto.ReviewRequest;
import oto.movietracker.dto.ReviewResponse;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.ReviewStatus;
import oto.movietracker.services.ModerationService;
import oto.movietracker.services.ReviewService;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/** Reviews of titles, reports about them, and the work of the moderators. The paths have no common start. */
@RestController
public class ReviewController {

    private final ReviewService reviewService;
    private final ModerationService moderationService;

    public ReviewController(ReviewService reviewService, ModerationService moderationService) {
        this.reviewService = reviewService;
        this.moderationService = moderationService;
    }

    // For everybody

    @GetMapping("/api/media/{id}/reviews")
    public PageResponse<ReviewResponse> getReviewsOfTitle(@PathVariable UUID id,
                                                          @RequestParam(required = false) @Min(1) @Max(10)
                                                          Integer minRating,
                                                          Pageable pageable) {
        return reviewService.getPublishedReviews(id, minRating, pageable);
    }

    // For logged-in users

    @PostMapping("/api/media/{id}/reviews")
    public ResponseEntity<ReviewDetailsResponse> createReview(@AuthenticationPrincipal User user,
                                                              @PathVariable UUID id,
                                                              @Valid @RequestBody ReviewRequest request) {
        ReviewDetailsResponse review = reviewService.create(user, id, request);
        return ResponseEntity.created(URI.create("/api/reviews/" + review.id())).body(review);
    }

    @GetMapping("/api/users/me/reviews")
    public PageResponse<ReviewDetailsResponse> getMyReviews(@AuthenticationPrincipal User user, Pageable pageable) {
        return reviewService.getOwnReviews(user.getId(), pageable);
    }

    @PutMapping("/api/reviews/{id}")
    public ReviewDetailsResponse updateReview(@AuthenticationPrincipal User user, @PathVariable UUID id,
                                              @Valid @RequestBody ReviewRequest request) {
        return reviewService.update(user.getId(), id, request);
    }

    @DeleteMapping("/api/reviews/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteReview(@AuthenticationPrincipal User user, @PathVariable UUID id) {
        reviewService.delete(user, id);
    }

    /** No {@code Location} header: a single report has no address of its own. */
    @PostMapping("/api/reviews/{id}/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public ReportResponse reportReview(@AuthenticationPrincipal User user, @PathVariable UUID id,
                                       @Valid @RequestBody ReportRequest request) {
        return reviewService.report(user, id, request);
    }

    // For moderators

    @GetMapping("/api/reviews")
    @PreAuthorize("hasAnyAuthority('MODERATOR','ADMIN')")
    public PageResponse<ReviewDetailsResponse> getReviews(@RequestParam(required = false) ReviewStatus status,
                                                          Pageable pageable) {
        return moderationService.getReviews(status, pageable);
    }

    @GetMapping("/api/reviews/reported")
    @PreAuthorize("hasAnyAuthority('MODERATOR','ADMIN')")
    public PageResponse<ReportedReview> getReportedReviews(Pageable pageable) {
        return moderationService.getReportedReviews(pageable);
    }

    @GetMapping("/api/reviews/{id}/reports")
    @PreAuthorize("hasAnyAuthority('MODERATOR','ADMIN')")
    public List<ReportResponse> getReports(@PathVariable UUID id) {
        return moderationService.getReports(id);
    }

    @PatchMapping("/api/reviews/{id}/status")
    @PreAuthorize("hasAnyAuthority('MODERATOR','ADMIN')")
    public ReviewDetailsResponse changeStatus(@AuthenticationPrincipal User user, @PathVariable UUID id,
                                              @Valid @RequestBody ModerationRequest request) {
        return moderationService.changeStatus(user, id, request);
    }
}
