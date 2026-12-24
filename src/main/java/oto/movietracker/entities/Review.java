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
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import oto.movietracker.entities.enums.ReviewStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * What a user thinks of a title. Each user has at most one review for a title.
 * {@code @DynamicUpdate} as in {@link User}: the author's change must not put back the old status of a review that
 * a moderator hides in the same moment.
 */
@Entity
@DynamicUpdate
@Table(name = "reviews",
        uniqueConstraints = @UniqueConstraint(name = "uk_reviews_author_media",
                columnNames = {"author_id", "media_id"}),
        indexes = @Index(name = "idx_reviews_media_status", columnList = "media_id, status"))
public class Review {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false, updatable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User author;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "media_id", nullable = false, updatable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Media media;

    @Min(1)
    @Max(10)
    @Column(nullable = false)
    private int rating;

    @Column(length = 100)
    private String title;

    @Column(length = 2000)
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReviewStatus status = ReviewStatus.PUBLISHED;

    @Column(length = 300)
    private String moderationNote;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected Review() {
        // for JPA
    }

    public Review(User author, Media media, int rating, String title, String body) {
        this.author = author;
        this.media = media;
        this.rating = rating;
        this.title = title;
        this.body = body;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    /** The change by the author. The status stays, so nobody can publish his hidden review again by editing it. */
    public void edit(int rating, String title, String body) {
        this.rating = rating;
        this.title = title;
        this.body = body;
        this.updatedAt = Instant.now();
    }

    /** The decision of a moderator. It does not change {@code updatedAt}, which is about the text. */
    public void moderate(ReviewStatus status, String moderationNote) {
        this.status = status;
        this.moderationNote = moderationNote;
    }

    public UUID getId() {
        return id;
    }

    public User getAuthor() {
        return author;
    }

    public Media getMedia() {
        return media;
    }

    public int getRating() {
        return rating;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public ReviewStatus getStatus() {
        return status;
    }

    public String getModerationNote() {
        return moderationNote;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
