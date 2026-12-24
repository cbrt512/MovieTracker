package oto.movietracker.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import oto.movietracker.dto.WatchlistResponse;
import oto.movietracker.entities.Watchlist;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WatchlistRepository extends JpaRepository<Watchlist, UUID> {

    /** The ownership check: the list of another user gives nothing, like an unknown id. */
    Optional<Watchlist> findByIdAndOwnerId(UUID id, UUID ownerId);

    boolean existsByOwnerIdAndName(UUID ownerId, String name);

    boolean existsByOwnerIdAndNameAndIdNot(UUID ownerId, String name, UUID id);

    /** {@code LEFT JOIN}, so an empty list is there too, with the count 0. */
    @Query("""
            SELECT new oto.movietracker.dto.WatchlistResponse(
                       w.id, w.name, w.description, w.isPublic, w.createdAt, COUNT(i))
            FROM Watchlist w LEFT JOIN WatchlistItem i ON i.watchlist = w
            WHERE w.owner.id = :ownerId
            GROUP BY w.id, w.name, w.description, w.isPublic, w.createdAt
            ORDER BY w.name
            """)
    List<WatchlistResponse> findByOwnerWithCount(@Param("ownerId") UUID ownerId);
}
