package oto.movietracker.dto;

import oto.movietracker.entities.enums.ReviewStatus;

import java.util.UUID;

/** A review in the queue of the moderators, with the number of its open reports. */
public record ReportedReview(
        UUID id,
        UUID mediaId,
        String mediaTitle,
        UUID authorId,
        String authorName,
        int rating,
        String title,
        String body,
        ReviewStatus status,
        long openReports
) {
}
