package oto.movietracker.repositories;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import oto.movietracker.entities.WatchlistItem;
import oto.movietracker.entities.enums.WatchStatus;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface WatchlistItemRepository extends JpaRepository<WatchlistItem, UUID> {

    long countByWatchlistId(UUID watchlistId);

    /** Is the title in any list of this user? */
    boolean existsByWatchlistOwnerIdAndMediaId(UUID ownerId, UUID mediaId);

    /** The ownership check of an item: it must be in this list, and the list must belong to this user. */
    @Query("""
            SELECT i FROM WatchlistItem i JOIN FETCH i.media
            WHERE i.id = :id AND i.watchlist.id = :watchlistId AND i.watchlist.owner.id = :ownerId
            """)
    Optional<WatchlistItem> findOwnItem(@Param("id") UUID id, @Param("watchlistId") UUID watchlistId,
                                        @Param("ownerId") UUID ownerId);

    /** One page of a list with its titles, in one query. A status that is null is off. */
    @Query("""
            SELECT i FROM WatchlistItem i JOIN FETCH i.media
            WHERE i.watchlist.id = :watchlistId
              AND (CAST(:status AS string) IS NULL OR i.status = :status)
            """)
    Page<WatchlistItem> findItems(@Param("watchlistId") UUID watchlistId, @Param("status") WatchStatus status,
                                  Pageable pageable);

    /**
     * The bulk update: one UPDATE for all items, without loading them. Gives the number of changed rows.
     * It goes directly to the database, so Hibernate must first write its waiting changes (flush)
     * and then forget its loaded entities (clear), because they still have the old status.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE WatchlistItem i SET i.status = :toStatus, i.finishedAt = :finishedAt
            WHERE i.watchlist.id = :watchlistId AND i.status = :fromStatus
            """)
    int changeStatus(@Param("watchlistId") UUID watchlistId, @Param("fromStatus") WatchStatus fromStatus,
                     @Param("toStatus") WatchStatus toStatus, @Param("finishedAt") Instant finishedAt);
}
