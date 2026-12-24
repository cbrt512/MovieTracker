package oto.movietracker.repositories;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import oto.movietracker.dto.FavouriteGenre;
import oto.movietracker.dto.RecommendationRow;
import oto.movietracker.dto.StatusCount;
import oto.movietracker.dto.TopRatedRow;
import oto.movietracker.dto.UpcomingEpisode;
import oto.movietracker.entities.Media;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The queries that compute something from many tables. They only read, so this is a plain {@link Repository}:
 * it has no save or delete.
 */
public interface InsightRepository extends Repository<Media, UUID> {

    // Statistics of one user
    // The service allows a title in only one list of a user. Only two requests at once can put it in two lists;
    // the queries below give the right result even then.

    /** {@code DISTINCT}: a title counts once, even if it is in two lists with the same status. */
    @Query("""
            SELECT new oto.movietracker.dto.StatusCount(i.status, COUNT(DISTINCT i.media.id))
            FROM WatchlistItem i
            WHERE i.watchlist.owner.id = :userId
            GROUP BY i.status
            """)
    List<StatusCount> countTitlesByStatus(@Param("userId") UUID userId);

    /** {@code EXISTS} and not a join: a movie is added once, even if it is completed in two lists. Null if no movie. */
    @Query("""
            SELECT SUM(m.runtimeMinutes) FROM Movie m
            WHERE EXISTS (SELECT i FROM WatchlistItem i
                          WHERE i.media.id = m.id AND i.watchlist.owner.id = :userId AND i.status = COMPLETED)
            """)
    Long sumMinutesOfCompletedMovies(@Param("userId") UUID userId);

    /** Null if the user has no reviews. */
    @Query("SELECT AVG(r.rating) FROM Review r WHERE r.author.id = :userId")
    Double findAverageRating(@Param("userId") UUID userId);

    @Query("""
            SELECT new oto.movietracker.dto.FavouriteGenre(g.id, g.name, COUNT(r))
            FROM Review r JOIN r.media m JOIN m.genres g
            WHERE r.author.id = :userId AND r.rating >= 7
            GROUP BY g.id, g.name
            ORDER BY COUNT(r) DESC, g.name
            """)
    List<FavouriteGenre> findFavouriteGenres(@Param("userId") UUID userId, Limit limit);

    // Titles

    /**
     * The best titles. The reviews and the critics are each reduced to one row per title before the join: joined
     * directly, 2 reviews and 3 critics would give 6 rows and a wrong count.
     * A sum with a null is null, so COALESCE takes the weighted score if both averages exist, else the one that does.
     * A filter that is null is off.
     */
    @Query(nativeQuery = true, value = """
            WITH community AS (
                SELECT media_id, AVG(rating) * 10 AS score, COUNT(*) AS review_count
                FROM reviews
                WHERE status = 'PUBLISHED'
                GROUP BY media_id
            ), critics AS (
                SELECT media_id, AVG(score) AS score
                FROM external_ratings
                GROUP BY media_id
            ), scored AS (
                SELECT m.id, m.title,
                       CASE WHEN s.id IS NULL THEN 'MOVIE' ELSE 'SERIES' END AS type,
                       c.score AS community_score,
                       COALESCE(c.review_count, 0) AS review_count,
                       k.score AS critic_score,
                       COALESCE(0.6 * c.score + 0.4 * k.score, c.score, k.score) AS score
                FROM media m
                LEFT JOIN series s ON s.id = m.id
                LEFT JOIN community c ON c.media_id = m.id
                LEFT JOIN critics k ON k.media_id = m.id
            )
            SELECT id, CAST(community_score AS double precision), review_count,
                   CAST(critic_score AS double precision), CAST(score AS double precision)
            FROM scored
            WHERE score IS NOT NULL
              AND review_count >= :minReviews
              AND (CAST(:type AS text) IS NULL OR type = CAST(:type AS text))
              AND (CAST(:genreId AS uuid) IS NULL
                   OR EXISTS (SELECT 1 FROM media_genres mg
                              WHERE mg.media_id = scored.id AND mg.genre_id = CAST(:genreId AS uuid)))
            ORDER BY scored.score DESC, scored.review_count DESC, title, id
            LIMIT :limit
            """)
    List<TopRatedRow> findTopRated(@Param("type") String type, @Param("genreId") UUID genreId,
                                   @Param("minReviews") int minReviews, @Param("limit") int limit);

    /**
     * Titles for the user. Each genre weighs more, the better he rated its titles (7 gives 1, 10 gives 4). A title
     * gets the sum of the weights of its genres. Titles that he has in a list or has reviewed are left out.
     */
    @Query(nativeQuery = true, value = """
            WITH genre_weights AS (
                SELECT mg.genre_id, SUM(r.rating - 6) AS weight
                FROM reviews r
                JOIN media_genres mg ON mg.media_id = r.media_id
                WHERE r.author_id = :userId AND r.rating >= 7
                GROUP BY mg.genre_id
            ), matches AS (
                SELECT mg.media_id, SUM(w.weight) AS match_score
                FROM media_genres mg
                JOIN genre_weights w ON w.genre_id = mg.genre_id
                GROUP BY mg.media_id
            ), critics AS (
                SELECT media_id, AVG(score) AS score
                FROM external_ratings
                GROUP BY media_id
            )
            SELECT m.id, CAST(x.match_score AS bigint), CAST(k.score AS double precision)
            FROM matches x
            JOIN media m ON m.id = x.media_id
            LEFT JOIN critics k ON k.media_id = m.id
            WHERE NOT EXISTS (SELECT 1 FROM reviews r WHERE r.media_id = m.id AND r.author_id = :userId)
              AND NOT EXISTS (SELECT 1 FROM watchlist_items i
                              JOIN watchlists w ON w.id = i.watchlist_id
                              WHERE i.media_id = m.id AND w.owner_id = :userId)
            ORDER BY x.match_score DESC, k.score DESC NULLS LAST, m.title, m.id
            LIMIT :limit
            """)
    List<RecommendationRow> findRecommendations(@Param("userId") UUID userId, @Param("limit") int limit);

    /**
     * {@code DISTINCT}: a series is there once, even if it is in two lists of the user.
     * A list where he dropped it does not count.
     */
    @Query("""
            SELECT DISTINCT new oto.movietracker.dto.UpcomingEpisode(
                s.id, s.title, s.posterUrl, s.network, s.nextEpisodeDate, s.nextEpisodeName)
            FROM WatchlistItem i JOIN Series s ON s.id = i.media.id
            WHERE i.watchlist.owner.id = :userId
              AND i.status <> DROPPED
              AND s.nextEpisodeDate BETWEEN :from AND :to
            ORDER BY s.nextEpisodeDate, s.title, s.id
            """)
    List<UpcomingEpisode> findUpcomingEpisodes(@Param("userId") UUID userId, @Param("from") LocalDate from,
                                               @Param("to") LocalDate to);
}
