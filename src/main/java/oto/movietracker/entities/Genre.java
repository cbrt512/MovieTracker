package oto.movietracker.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicUpdate;

import java.util.UUID;

/**
 * A genre, e.g. Drama. It has no list of its titles: the link belongs to {@link Media}.
 * {@code @DynamicUpdate} as in {@link User}: an import that saves the TMDB name must not write back an old name.
 */
@Entity
@DynamicUpdate
@Table(name = "genres")
public class Genre {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 50)
    private String name;

    /**
     * The name on TMDB, null if no import has used this genre yet. Imports search by it first,
     * so a genre that an admin renamed is found again.
     */
    @Column(unique = true, length = 50)
    private String tmdbName;

    protected Genre() {
        // for JPA
    }

    public Genre(String name) {
        this.name = name;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getTmdbName() {
        return tmdbName;
    }

    public void setTmdbName(String tmdbName) {
        this.tmdbName = tmdbName;
    }
}
