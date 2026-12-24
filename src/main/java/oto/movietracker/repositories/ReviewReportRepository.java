package oto.movietracker.repositories;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import oto.movietracker.dto.ReportedReview;
import oto.movietracker.entities.ReviewReport;

import java.util.List;
import java.util.UUID;

public interface ReviewReportRepository extends JpaRepository<ReviewReport, UUID> {

    boolean existsByReviewIdAndReporterId(UUID reviewId, UUID reporterId);

    /**
     * The queue: each review with open reports once, most reported first.
     * Spring cannot make the count query here: because of {@code GROUP BY} it must count reviews and not reports.
     */
    @Query(value = """
            SELECT new oto.movietracker.dto.ReportedReview(
                       r.id, m.id, m.title, a.id, a.displayName, r.rating, r.title, r.body, r.status, COUNT(p))
            FROM ReviewReport p JOIN p.review r JOIN r.media m JOIN r.author a
            WHERE p.status = OPEN
            GROUP BY r.id, m.id, m.title, a.id, a.displayName, r.rating, r.title, r.body, r.status
            ORDER BY COUNT(p) DESC, r.id
            """,
            countQuery = "SELECT COUNT(DISTINCT p.review.id) FROM ReviewReport p WHERE p.status = OPEN")
    Page<ReportedReview> findReportedReviews(Pageable pageable);

    @Query("""
            SELECT p FROM ReviewReport p JOIN FETCH p.reporter
            WHERE p.review.id = :reviewId
            ORDER BY p.createdAt, p.id
            """)
    List<ReviewReport> findByReview(@Param("reviewId") UUID reviewId);

    /** Bulk update, like {@code changeStatus} in {@link WatchlistItemRepository}. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE ReviewReport p SET p.status = RESOLVED WHERE p.review.id = :reviewId AND p.status = OPEN")
    int resolveOpenReports(@Param("reviewId") UUID reviewId);
}
