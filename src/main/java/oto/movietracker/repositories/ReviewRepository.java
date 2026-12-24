package oto.movietracker.repositories;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import oto.movietracker.dto.MediaRating;
import oto.movietracker.entities.Review;
import oto.movietracker.entities.enums.ReviewStatus;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The answers show the name of the author. He is lazy, so without a join Hibernate would load the authors
 * after the reviews (N+1 queries). {@code JOIN FETCH} and {@code @EntityGraph} load them in the same query.
 */
public interface ReviewRepository extends JpaRepository<Review, UUID> {

    boolean existsByAuthorIdAndMediaId(UUID authorId, UUID mediaId);

    /** The ownership check: the review of another user gives nothing, like an unknown id. */
    Optional<Review> findByIdAndAuthorId(UUID id, UUID authorId);

    Optional<Review> findByIdAndStatus(UUID id, ReviewStatus status);

    /** The public reviews of a title. Spring makes the query from the name; the entity graph adds the author. */
    @EntityGraph(attributePaths = "author")
    Page<Review> findByMediaIdAndStatusAndRatingGreaterThanEqual(UUID mediaId, ReviewStatus status, int minRating,
                                                                 Pageable pageable);

    @Query("""
            SELECT r FROM Review r JOIN FETCH r.author JOIN FETCH r.media
            WHERE r.id = :id
            """)
    Optional<Review> findWithAuthorAndMedia(@Param("id") UUID id);

    /** All reviews of one user, the hidden ones too. */
    @Query("""
            SELECT r FROM Review r JOIN FETCH r.author JOIN FETCH r.media
            WHERE r.author.id = :authorId
            """)
    Page<Review> findOwnReviews(@Param("authorId") UUID authorId, Pageable pageable);

    /** For the moderators. A status that is null is off. */
    @Query("""
            SELECT r FROM Review r JOIN FETCH r.author JOIN FETCH r.media
            WHERE (CAST(:status AS string) IS NULL OR r.status = :status)
            """)
    Page<Review> findForModeration(@Param("status") ReviewStatus status, Pageable pageable);

    /** One query for all given titles. A title without published reviews has no row in the answer. */
    @Query("""
            SELECT new oto.movietracker.dto.MediaRating(r.media.id, AVG(r.rating), COUNT(r))
            FROM Review r
            WHERE r.media.id IN :mediaIds AND r.status = PUBLISHED
            GROUP BY r.media.id
            """)
    List<MediaRating> findRatings(@Param("mediaIds") Collection<UUID> mediaIds);

    /**
     * The ids of the newest reviews of each given title. {@code ROW_NUMBER} numbers the reviews of each title
     * on its own, from the newest; a plain {@code LIMIT} would count all titles together.
     */
    @Query(nativeQuery = true, value = """
            SELECT id FROM (
                SELECT id, ROW_NUMBER() OVER (PARTITION BY media_id ORDER BY created_at DESC, id) AS place
                FROM reviews
                WHERE media_id IN (:mediaIds) AND status = 'PUBLISHED'
            ) numbered
            WHERE place <= :limit
            """)
    List<UUID> findNewestIds(@Param("mediaIds") Collection<UUID> mediaIds, @Param("limit") int limit);

    @Query("""
            SELECT r FROM Review r JOIN FETCH r.author
            WHERE r.id IN :ids
            ORDER BY r.createdAt DESC, r.id
            """)
    List<Review> findWithAuthors(@Param("ids") Collection<UUID> ids);
}
