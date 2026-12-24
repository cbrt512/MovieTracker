package oto.movietracker.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import oto.movietracker.entities.enums.RatingSource;

import java.time.Instant;
import java.util.UUID;

/** A critic score from outside. A title has at most one of each source. */
@Entity
@Table(name = "external_ratings", uniqueConstraints =
        @UniqueConstraint(name = "uk_external_ratings_media_source", columnNames = {"media_id", "source"}))
public class ExternalRating {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** The owning side: this table has the foreign key. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "media_id", nullable = false)
    private Media media;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RatingSource source;

    /** Always 0 to 100, so that the sources can be compared. Hibernate also makes a CHECK constraint of this. */
    @Min(0)
    @Max(100)
    @Column(nullable = false)
    private int score;

    /** As the source writes it, e.g. 8.8/10 or 94%. */
    @Column(nullable = false)
    private String rawValue;

    @Column(nullable = false)
    private Instant fetchedAt;

    protected ExternalRating() {
        // for JPA
    }

    public ExternalRating(RatingSource source, int score, String rawValue) {
        this.source = source;
        update(score, rawValue);
    }

    /** A newer score of the same source. */
    public void update(int score, String rawValue) {
        this.score = score;
        this.rawValue = rawValue;
        this.fetchedAt = Instant.now();
    }

    /** Only for {@link Media#addExternalRating} and {@link Media#removeExternalRating}. */
    void setMedia(Media media) {
        this.media = media;
    }

    public UUID getId() {
        return id;
    }

    public Media getMedia() {
        return media;
    }

    public RatingSource getSource() {
        return source;
    }

    public int getScore() {
        return score;
    }

    public String getRawValue() {
        return rawValue;
    }

    public Instant getFetchedAt() {
        return fetchedAt;
    }
}
