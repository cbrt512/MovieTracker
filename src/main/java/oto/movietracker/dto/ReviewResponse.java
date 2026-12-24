package oto.movietracker.dto;

import oto.movietracker.entities.Review;

import java.time.Instant;
import java.util.UUID;

/** A review as everybody sees it. Who wrote it: only the id and the display name, never the email. */
public record ReviewResponse(
        UUID id,
        UUID mediaId,
        UUID authorId,
        String authorName,
        int rating,
        String title,
        String body,
        Instant createdAt,
        Instant updatedAt
) {
    public static ReviewResponse from(Review review) {
        return new ReviewResponse(review.getId(), review.getMedia().getId(),
                review.getAuthor().getId(), review.getAuthor().getDisplayName(),
                review.getRating(), review.getTitle(), review.getBody(),
                review.getCreatedAt(), review.getUpdatedAt());
    }
}
