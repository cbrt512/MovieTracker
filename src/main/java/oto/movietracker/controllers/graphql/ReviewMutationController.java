package oto.movietracker.controllers.graphql;

import jakarta.validation.Valid;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;

import oto.movietracker.dto.ReviewDetailsResponse;
import oto.movietracker.dto.ReviewRequest;
import oto.movietracker.entities.User;
import oto.movietracker.services.ReviewService;

import java.util.UUID;

/** The GraphQL mutation. It takes the same record as REST, so the same rules hold. */
@Controller
public class ReviewMutationController {

    private final ReviewService reviewService;

    public ReviewMutationController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @MutationMapping
    public ReviewDetailsResponse addReview(@AuthenticationPrincipal User user, @Argument UUID mediaId,
                                           @Argument @Valid ReviewRequest input) {
        return reviewService.create(user, mediaId, input);
    }
}
