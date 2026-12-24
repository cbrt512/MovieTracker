package oto.movietracker.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import oto.movietracker.dto.GenreWithCount;
import oto.movietracker.entities.Genre;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GenreRepository extends JpaRepository<Genre, UUID> {

    Optional<Genre> findByNameIgnoreCase(String name);

    Optional<Genre> findByTmdbNameIgnoreCase(String tmdbName);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, UUID id);

    /**
     * For imports: adds a genre with its TMDB name, or does nothing if the name is there already.
     * Waits if another transaction is adding the same name. A normal {@code save} would fail.
     */
    @Modifying
    @Query(value = """
            INSERT INTO genres (id, name, tmdb_name) VALUES (gen_random_uuid(), :name, :name)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    void insertIfMissing(String name);

    /** {@code RIGHT JOIN} keeps the genres without titles; {@code COUNT(m)} does not count nulls, so they get 0. */
    @Query("""
            SELECT new oto.movietracker.dto.GenreWithCount(g.id, g.name, COUNT(m))
            FROM Media m RIGHT JOIN m.genres g
            GROUP BY g.id, g.name
            ORDER BY g.name
            """)
    List<GenreWithCount> findAllWithCount();
}
