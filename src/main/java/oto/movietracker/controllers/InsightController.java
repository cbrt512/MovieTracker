package oto.movietracker.controllers;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import oto.movietracker.dto.RecommendedTitle;
import oto.movietracker.dto.StatsResponse;
import oto.movietracker.dto.TopRatedTitle;
import oto.movietracker.dto.UpcomingEpisode;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.MediaType;
import oto.movietracker.services.InsightService;

import java.util.List;
import java.util.UUID;

/** What the application computes from lists, reviews and critic scores. The paths have no common start. */
@RestController
public class InsightController {

    private final InsightService insightService;

    public InsightController(InsightService insightService) {
        this.insightService = insightService;
    }

    /** For everybody. With {@code minReviews=0} also titles that only critics have rated. */
    @GetMapping("/api/media/top-rated")
    public List<TopRatedTitle> getTopRated(@RequestParam(required = false) MediaType type,
                                           @RequestParam(required = false) UUID genreId,
                                           @RequestParam(defaultValue = "1") @Min(0) int minReviews,
                                           @RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit) {
        return insightService.getTopRated(type, genreId, minReviews, limit);
    }

    // For logged-in users, about themselves

    @GetMapping("/api/users/me/stats")
    public StatsResponse getMyStats(@AuthenticationPrincipal User user) {
        return insightService.getStats(user.getId());
    }

    @GetMapping("/api/users/me/recommendations")
    public List<RecommendedTitle> getMyRecommendations(@AuthenticationPrincipal User user,
                                                       @RequestParam(defaultValue = "10") @Min(1) @Max(50)
                                                       int limit) {
        return insightService.getRecommendations(user.getId(), limit);
    }

    @GetMapping("/api/users/me/upcoming-episodes")
    public List<UpcomingEpisode> getMyUpcomingEpisodes(@AuthenticationPrincipal User user,
                                                       @RequestParam(defaultValue = "30") @Min(1) @Max(365)
                                                       int days) {
        return insightService.getUpcomingEpisodes(user.getId(), days);
    }
}
