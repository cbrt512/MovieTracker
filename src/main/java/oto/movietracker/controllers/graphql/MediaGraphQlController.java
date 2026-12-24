package oto.movietracker.controllers.graphql;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.BatchMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;

import oto.movietracker.dto.MediaResponse;
import oto.movietracker.dto.ReviewResponse;
import oto.movietracker.dto.WatchlistResponse;
import oto.movietracker.entities.User;
import oto.movietracker.entities.enums.MediaType;
import oto.movietracker.services.MediaService;
import oto.movietracker.services.ReviewService;
import oto.movietracker.services.WatchlistService;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The GraphQL queries. Each method has the name of its field in {@code schema.graphqls}. */
@Controller
public class MediaGraphQlController {

    private final MediaService mediaService;
    private final ReviewService reviewService;
    private final WatchlistService watchlistService;

    public MediaGraphQlController(MediaService mediaService, ReviewService reviewService,
                                  WatchlistService watchlistService) {
        this.mediaService = mediaService;
        this.reviewService = reviewService;
        this.watchlistService = watchlistService;
    }

    @QueryMapping
    public MediaResponse media(@Argument UUID id) {
        return mediaService.getMedia(id);
    }

    @QueryMapping
    public List<MediaResponse> mediaList(@Argument MediaType type, @Argument String title, @Argument int page,
                                         @Argument int size) {
        return mediaService.searchDetails(type, title, page, size);
    }

    @QueryMapping
    public List<WatchlistResponse> myWatchlists(@AuthenticationPrincipal User user) {
        return watchlistService.getOwnWatchlists(user.getId());
    }

    /** Runs only if the query asks for reviews, and once for all titles of the answer (no N+1 queries). */
    @BatchMapping(typeName = "Media")
    public Map<MediaResponse, List<ReviewResponse>> reviews(List<MediaResponse> titles) {
        Map<UUID, List<ReviewResponse>> reviewsById =
                reviewService.getNewestReviews(titles.stream().map(MediaResponse::id).toList());
        Map<MediaResponse, List<ReviewResponse>> reviewsByTitle = new HashMap<>();
        for (MediaResponse title : titles) {
            reviewsByTitle.put(title, reviewsById.get(title.id()));
        }
        return reviewsByTitle;
    }
}
