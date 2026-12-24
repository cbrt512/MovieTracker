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

import oto.movietracker.entities.enums.WatchStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * A title in a list: the join entity between {@link Watchlist} and {@link Media}.
 * A plain {@code @ManyToMany} could not hold the status, the progress and the note.
 */
@Entity
@Table(name = "watchlist_items",
        uniqueConstraints = @UniqueConstraint(name = "uk_watchlist_items_watchlist_media",
                columnNames = {"watchlist_id", "media_id"}),
        indexes = @Index(name = "idx_watchlist_items_media", columnList = "media_id"))
public class WatchlistItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "watchlist_id", nullable = false, updatable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Watchlist watchlist;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "media_id", nullable = false, updatable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Media media;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WatchStatus status;

    private Integer currentSeason;

    private Integer currentEpisode;

    @Column(length = 300)
    private String note;

    @Column(nullable = false, updatable = false)
    private Instant addedAt;

    private Instant finishedAt;

    protected WatchlistItem() {
        // for JPA
    }

    public WatchlistItem(Watchlist watchlist, Media media, WatchStatus status, String note) {
        this.watchlist = watchlist;
        this.media = media;
        this.note = note;
        this.addedAt = Instant.now();
        changeStatus(status);
    }

    /** Only a completed title has a finish time. Completing it again keeps the first one. */
    public void changeStatus(WatchStatus status) {
        if (status != WatchStatus.COMPLETED) {
            finishedAt = null;
        } else if (this.status != WatchStatus.COMPLETED) {
            finishedAt = Instant.now();
        }
        this.status = status;
    }

    /** Both are null for a movie. */
    public void setProgress(Integer currentSeason, Integer currentEpisode) {
        this.currentSeason = currentSeason;
        this.currentEpisode = currentEpisode;
    }

    public UUID getId() {
        return id;
    }

    public Watchlist getWatchlist() {
        return watchlist;
    }

    public Media getMedia() {
        return media;
    }

    public WatchStatus getStatus() {
        return status;
    }

    public Integer getCurrentSeason() {
        return currentSeason;
    }

    public Integer getCurrentEpisode() {
        return currentEpisode;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public Instant getAddedAt() {
        return addedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }
}
