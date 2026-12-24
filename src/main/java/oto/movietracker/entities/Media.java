package oto.movietracker.entities;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import oto.movietracker.entities.enums.MediaType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A title: what a {@link Movie} and a {@link Series} have in common.
 * With {@code JOINED} the common columns are in the table media, and each subclass has a table with only its own.
 * Lists and reviews can so point to one table, whatever the type of the title.
 */
@Entity
@Inheritance(strategy = InheritanceType.JOINED)
@Table(name = "media", indexes = {
        @Index(name = "idx_media_title", columnList = "title"),
        @Index(name = "idx_media_release_date", columnList = "release_date")
})
public abstract class Media {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 200)
    private String title;

    private String originalTitle;

    @Column(columnDefinition = "text")
    private String overview;

    private LocalDate releaseDate;

    /** ISO code, e.g. en. */
    @Column(length = 5)
    private String originalLanguage;

    private String posterUrl;

    /** The id on IMDb, e.g. tt0133093. Null if unknown: a unique column may hold many nulls. */
    @Column(unique = true, length = 12)
    private String imdbId;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    /** When the third-party APIs last gave data. Null for a title made by hand. */
    private Instant externalDataUpdatedAt;

    /** No cascade: a genre lives on without its titles. A Set, so that a title has a genre only once. */
    @ManyToMany
    @JoinTable(name = "media_genres",
            joinColumns = @JoinColumn(name = "media_id"),
            inverseJoinColumns = @JoinColumn(name = "genre_id"))
    private Set<Genre> genres = new HashSet<>();

    /** Saved and deleted together with the title. */
    @OneToMany(mappedBy = "media", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ExternalRating> externalRatings = new ArrayList<>();

    protected Media() {
        // for JPA
    }

    protected Media(String title) {
        this.title = title;
    }

    /** Each subclass says what it is. */
    public abstract MediaType getType();

    // Both sides of the relationship: the list here, and the foreign key in the rating

    public void addExternalRating(ExternalRating rating) {
        externalRatings.add(rating);
        rating.setMedia(this);
    }

    public void removeExternalRating(ExternalRating rating) {
        externalRatings.remove(rating);
        rating.setMedia(null);
    }

    // Getters and setters

    public UUID getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getOriginalTitle() {
        return originalTitle;
    }

    public void setOriginalTitle(String originalTitle) {
        this.originalTitle = originalTitle;
    }

    public String getOverview() {
        return overview;
    }

    public void setOverview(String overview) {
        this.overview = overview;
    }

    public LocalDate getReleaseDate() {
        return releaseDate;
    }

    public void setReleaseDate(LocalDate releaseDate) {
        this.releaseDate = releaseDate;
    }

    public String getOriginalLanguage() {
        return originalLanguage;
    }

    public void setOriginalLanguage(String originalLanguage) {
        this.originalLanguage = originalLanguage;
    }

    public String getPosterUrl() {
        return posterUrl;
    }

    public void setPosterUrl(String posterUrl) {
        this.posterUrl = posterUrl;
    }

    public String getImdbId() {
        return imdbId;
    }

    public void setImdbId(String imdbId) {
        this.imdbId = imdbId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExternalDataUpdatedAt() {
        return externalDataUpdatedAt;
    }

    public void setExternalDataUpdatedAt(Instant externalDataUpdatedAt) {
        this.externalDataUpdatedAt = externalDataUpdatedAt;
    }

    public Set<Genre> getGenres() {
        return genres;
    }

    public void setGenres(Set<Genre> genres) {
        this.genres = genres;
    }

    public List<ExternalRating> getExternalRatings() {
        return externalRatings;
    }
}
