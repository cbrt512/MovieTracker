package oto.movietracker.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import oto.movietracker.entities.Movie;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/** Finds only titles of this type: the id of a series gives nothing. */
public interface MovieRepository extends JpaRepository<Movie, UUID> {

    boolean existsByTmdbId(Integer tmdbId);

    /** Which of these TMDB ids do we have already? */
    @Query("SELECT m.tmdbId FROM Movie m WHERE m.tmdbId IN :tmdbIds")
    Set<Integer> findImportedTmdbIds(@Param("tmdbIds") Collection<Integer> tmdbIds);
}
