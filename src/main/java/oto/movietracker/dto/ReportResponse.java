package oto.movietracker.dto;

import oto.movietracker.entities.ReviewReport;
import oto.movietracker.entities.enums.ReportReason;
import oto.movietracker.entities.enums.ReportStatus;

import java.time.Instant;
import java.util.UUID;

public record ReportResponse(
        UUID id,
        UUID reviewId,
        UUID reporterId,
        String reporterName,
        ReportReason reason,
        String details,
        ReportStatus status,
        Instant createdAt
) {
    public static ReportResponse from(ReviewReport report) {
        return new ReportResponse(report.getId(), report.getReview().getId(),
                report.getReporter().getId(), report.getReporter().getDisplayName(),
                report.getReason(), report.getDetails(), report.getStatus(), report.getCreatedAt());
    }
}
