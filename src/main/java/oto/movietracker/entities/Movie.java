package oto.movietracker.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import oto.movietracker.entities.enums.MediaType;

import java.math.BigDecimal;

/** A movie. Its table has the same id as the row in media, as primary key and foreign key. */
@Entity
@Table(name = "movies")
public class Movie extends Media {

    /** The id on TMDB. Here and not in Media, because TMDB can give a movie and a series the same number. */
    @Column(unique = true)
    private Integer tmdbId;

    private Integer runtimeMinutes;

    /** In US dollars. */
    @Column(precision = 15, scale = 2)
    private BigDecimal boxOffice;

    protected Movie() {
        // for JPA
    }

    public Movie(String title) {
        super(title);
    }

    @Override
    public MediaType getType() {
        return MediaType.MOVIE;
    }

    public Integer getTmdbId() {
        return tmdbId;
    }

    public void setTmdbId(Integer tmdbId) {
        this.tmdbId = tmdbId;
    }

    public Integer getRuntimeMinutes() {
        return runtimeMinutes;
    }

    public void setRuntimeMinutes(Integer runtimeMinutes) {
        this.runtimeMinutes = runtimeMinutes;
    }

    public BigDecimal getBoxOffice() {
        return boxOffice;
    }

    public void setBoxOffice(BigDecimal boxOffice) {
        this.boxOffice = boxOffice;
    }
}
