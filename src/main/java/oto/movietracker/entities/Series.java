package oto.movietracker.entities;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import oto.movietracker.entities.enums.AiringStatus;
import oto.movietracker.entities.enums.MediaType;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** A series with its seasons. */
@Entity
@Table(name = "series", indexes = @Index(name = "idx_series_next_episode_date", columnList = "next_episode_date"))
public class Series extends Media {

    /** The id on TMDB, see {@link Movie}. */
    @Column(unique = true)
    private Integer tmdbId;

    @Column(unique = true)
    private Integer tvmazeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AiringStatus airingStatus;

    private String network;

    private LocalDate nextEpisodeDate;

    private String nextEpisodeName;

    /** Saved and deleted together with the series. */
    @OneToMany(mappedBy = "series", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("seasonNumber")
    private List<Season> seasons = new ArrayList<>();

    protected Series() {
        // for JPA
    }

    public Series(String title, AiringStatus airingStatus) {
        super(title);
        this.airingStatus = airingStatus;
    }

    @Override
    public MediaType getType() {
        return MediaType.SERIES;
    }

    // Both sides of the relationship: the list here, and the foreign key in the season

    public void addSeason(Season season) {
        seasons.add(season);
        season.setSeries(this);
    }

    public void removeSeason(Season season) {
        seasons.remove(season);
        season.setSeries(null);
    }

    // Getters and setters

    public Integer getTmdbId() {
        return tmdbId;
    }

    public void setTmdbId(Integer tmdbId) {
        this.tmdbId = tmdbId;
    }

    public Integer getTvmazeId() {
        return tvmazeId;
    }

    public void setTvmazeId(Integer tvmazeId) {
        this.tvmazeId = tvmazeId;
    }

    public AiringStatus getAiringStatus() {
        return airingStatus;
    }

    public void setAiringStatus(AiringStatus airingStatus) {
        this.airingStatus = airingStatus;
    }

    public String getNetwork() {
        return network;
    }

    public void setNetwork(String network) {
        this.network = network;
    }

    public LocalDate getNextEpisodeDate() {
        return nextEpisodeDate;
    }

    public void setNextEpisodeDate(LocalDate nextEpisodeDate) {
        this.nextEpisodeDate = nextEpisodeDate;
    }

    public String getNextEpisodeName() {
        return nextEpisodeName;
    }

    public void setNextEpisodeName(String nextEpisodeName) {
        this.nextEpisodeName = nextEpisodeName;
    }

    public List<Season> getSeasons() {
        return seasons;
    }
}
