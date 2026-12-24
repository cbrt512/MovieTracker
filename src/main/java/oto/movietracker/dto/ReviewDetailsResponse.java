package oto.movietracker.dto;

import oto.movietracker.entities.Review;
import oto.movietracker.entities.enums.ReviewStatus;

import java.time.Instant;
import java.util.UUID;

/** A review for its author and for moderators: also with the title it is about, the status and the moderation note. */
public record ReviewDetailsResponse(
        UUID id,
        UUID mediaId,
        String mediaTitle,
        UUID authorId,
        String authorName,
        int rating,
        String title,
        String body,
        ReviewStatus status,
        String moderationNote,
        Instant createdAt,
        Instant updatedAt
) {
    public static ReviewDetailsResponse from(Review review) {
        return new ReviewDetailsResponse(review.getId(), review.getMedia().getId(), review.getMedia().getTitle(),
                review.getAuthor().getId(), review.getAuthor().getDisplayName(),
                review.getRating(), review.getTitle(), review.getBody(),
                review.getStatus(), review.getModerationNote(),
                review.getCreatedAt(), review.getUpdatedAt());
    }
}
