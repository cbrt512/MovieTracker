package oto.movietracker.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import oto.movietracker.entities.enums.ReportReason;
import oto.movietracker.entities.enums.ReportStatus;

import java.time.Instant;
import java.util.UUID;

/** A user tells the moderators that a review breaks the rules. He can report each review once. */
@Entity
@Table(name = "review_reports",
        uniqueConstraints = @UniqueConstraint(name = "uk_review_reports_review_reporter",
                columnNames = {"review_id", "reporter_id"}),
        indexes = @Index(name = "idx_review_reports_review_status", columnList = "review_id, status"))
public class ReviewReport {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "review_id", nullable = false, updatable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Review review;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_id", nullable = false, updatable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User reporter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private ReportReason reason;

    @Column(updatable = false, length = 300)
    private String details;

    /** Changed only by the bulk update in {@code ReviewReportRepository}. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportStatus status = ReportStatus.OPEN;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected ReviewReport() {
        // for JPA
    }

    public ReviewReport(Review review, User reporter, ReportReason reason, String details) {
        this.review = review;
        this.reporter = reporter;
        this.reason = reason;
        this.details = details;
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public Review getReview() {
        return review;
    }

    public User getReporter() {
        return reporter;
    }

    public ReportReason getReason() {
        return reason;
    }

    public String getDetails() {
        return details;
    }

    public ReportStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
