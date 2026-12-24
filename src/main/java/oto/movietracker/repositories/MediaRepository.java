package oto.movietracker.repositories;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import oto.movietracker.entities.Media;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Movies and series together: {@code findById} gives a Movie or a Series object. */
public interface MediaRepository extends JpaRepository<Media, UUID> {

    /** Does any title have this genre? */
    boolean existsByGenresId(UUID genreId);

    /** Does any imported title have this genre? Only imports set this date. */
    boolean existsByGenresIdAndExternalDataUpdatedAtIsNotNull(UUID genreId);

    boolean existsByImdbId(String imdbId);

    boolean existsByImdbIdAndIdNot(String imdbId, UUID id);

    /**
     * The catalogue search. A genre or date that is null is off; the types are never empty and the pattern is never
     * null, see {@link LikePattern}. The casts are needed because PostgreSQL cannot guess the type of a null parameter.
     * {@code EXISTS} and not a join: a join would repeat a title, once for each of its genres.
     */
    @Query("""
            SELECT m FROM Media m
            WHERE TYPE(m) IN :types
              AND LOWER(m.title) LIKE LOWER(:pattern) ESCAPE '!'
              AND (CAST(:genreId AS uuid) IS NULL
                   OR EXISTS (SELECT g FROM m.genres g WHERE g.id = :genreId))
              AND (CAST(:releasedFrom AS LocalDate) IS NULL OR m.releaseDate >= :releasedFrom)
              AND (CAST(:releasedTo AS LocalDate) IS NULL OR m.releaseDate <= :releasedTo)
            """)
    Page<Media> search(@Param("types") List<Class<? extends Media>> types, @Param("pattern") String pattern,
                       @Param("genreId") UUID genreId, @Param("releasedFrom") LocalDate releasedFrom,
                       @Param("releasedTo") LocalDate releasedTo, Pageable pageable);
}
