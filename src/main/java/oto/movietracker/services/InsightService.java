package oto.movietracker.services;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import oto.movietracker.dto.CommunityRating;
import oto.movietracker.dto.MediaSummary;
import oto.movietracker.dto.RecommendationRow;
import oto.movietracker.dto.RecommendedTitle;
import oto.movietracker.dto.StatsResponse;
import oto.movietracker.dto.StatusCount;
import oto.movietracker.dto.TopRatedRow;
import oto.movietracker.dto.TopRatedTitle;
import oto.movietracker.dto.UpcomingEpisode;
import oto.movietracker.entities.Media;
import oto.movietracker.entities.enums.MediaType;
import oto.movietracker.entities.enums.WatchStatus;
import oto.movietracker.repositories.InsightRepository;
import oto.movietracker.repositories.MediaRepository;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Top titles, statistics, recommendations and upcoming episodes. The database computes and sorts; this class loads
 * the titles for the found ids and rounds the numbers.
 */
@Service
public class InsightService {

    private static final int FAVOURITE_GENRES = 5;

    private final InsightRepository insightRepository;
    private final MediaRepository mediaRepository;

    public InsightService(InsightRepository insightRepository, MediaRepository mediaRepository) {
        this.insightRepository = insightRepository;
        this.mediaRepository = mediaRepository;
    }

    /** The native query does not know our enum, so it gets the name. */
    @Transactional(readOnly = true)
    public List<TopRatedTitle> getTopRated(MediaType type, UUID genreId, int minReviews, int limit) {
        List<TopRatedRow> rows = insightRepository.findTopRated(type == null ? null : type.name(), genreId,
                minReviews, limit);
        Map<UUID, MediaSummary> titles = loadTitles(rows.stream().map(TopRatedRow::mediaId).toList());
        return rows.stream()
                .filter(row -> titles.containsKey(row.mediaId()))
                .map(row -> new TopRatedTitle(titles.get(row.mediaId()), round(row.score()), communityRating(row),
                        round(row.criticScore())))
                .toList();
    }

    @Transactional(readOnly = true)
    public StatsResponse getStats(UUID userId) {
        Map<WatchStatus, Long> titlesByStatus = new EnumMap<>(WatchStatus.class);
        for (WatchStatus status : WatchStatus.values()) {
            titlesByStatus.put(status, 0L);
        }
        for (StatusCount row : insightRepository.countTitlesByStatus(userId)) {
            titlesByStatus.put(row.status(), row.count());
        }
        Long minutes = insightRepository.sumMinutesOfCompletedMovies(userId);
        return new StatsResponse(titlesByStatus, minutes == null ? 0 : minutes,
                round(insightRepository.findAverageRating(userId)),
                insightRepository.findFavouriteGenres(userId, Limit.of(FAVOURITE_GENRES)));
    }

    @Transactional(readOnly = true)
    public List<RecommendedTitle> getRecommendations(UUID userId, int limit) {
        List<RecommendationRow> rows = insightRepository.findRecommendations(userId, limit);
        Map<UUID, MediaSummary> titles = loadTitles(rows.stream().map(RecommendationRow::mediaId).toList());
        return rows.stream()
                .filter(row -> titles.containsKey(row.mediaId()))
                .map(row -> new RecommendedTitle(titles.get(row.mediaId()), row.matchScore(),
                        round(row.criticScore())))
                .toList();
    }

    /** From today up to and including the day that is {@code days} days later. */
    @Transactional(readOnly = true)
    public List<UpcomingEpisode> getUpcomingEpisodes(UUID userId, int days) {
        LocalDate today = LocalDate.now();
        return insightRepository.findUpcomingEpisodes(userId, today, today.plusDays(days));
    }

    /** {@code findAllById} gives no fixed order, so the callers go through their sorted rows and look up here. */
    private Map<UUID, MediaSummary> loadTitles(List<UUID> ids) {
        Map<UUID, MediaSummary> titles = new HashMap<>();
        for (Media media : mediaRepository.findAllById(ids)) {
            titles.put(media.getId(), MediaSummary.from(media));
        }
        return titles;
    }

    /** The query has the average from 0 to 100; users know their own scale, from 1 to 10. */
    private static CommunityRating communityRating(TopRatedRow row) {
        if (row.communityScore() == null) {
            return CommunityRating.NONE;
        }
        return new CommunityRating(round(row.communityScore() / 10), row.reviewCount());
    }

    /** One decimal. No average stays null. */
    private static Double round(Double value) {
        return value == null ? null : Math.round(value * 10) / 10.0;
    }
}
