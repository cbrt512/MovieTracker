package oto.movietracker.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import oto.movietracker.entities.Series;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Finds only titles of this type: the id of a movie gives nothing. */
public interface SeriesRepository extends JpaRepository<Series, UUID> {

    boolean existsByTmdbId(Integer tmdbId);

    Optional<Series> findByTvmazeId(Integer tvmazeId);

    /** Which of these TMDB ids do we have already? */
    @Query("SELECT s.tmdbId FROM Series s WHERE s.tmdbId IN :tmdbIds")
    Set<Integer> findImportedTmdbIds(@Param("tmdbIds") Collection<Integer> tmdbIds);
}
