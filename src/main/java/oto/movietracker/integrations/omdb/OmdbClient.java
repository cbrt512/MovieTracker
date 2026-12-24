package oto.movietracker.integrations.omdb;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import oto.movietracker.dto.CriticRating;
import oto.movietracker.exceptions.ExternalServiceException;
import oto.movietracker.exceptions.ExternalServiceNotConfiguredException;

import java.util.List;

/** Calls OMDb, which has the critic scores. Retry as in {@code TmdbClient}. */
@Component
@Retryable(maxRetries = 1, delay = 500, includes = {ResourceAccessException.class,
        HttpServerErrorException.class, HttpClientErrorException.TooManyRequests.class})
public class OmdbClient {

    private final RestClient restClient;
    private final String apiKey;

    public OmdbClient(RestClient.Builder builder,
                      @Value("${omdb.base-url}") String baseUrl,
                      @Value("${omdb.api-key}") String apiKey) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.apiKey = apiKey;
    }

    /** The scores of a title, without those that have no usable value. The list can be empty. */
    public List<CriticRating> getRatings(String imdbId) {
        if (apiKey.isBlank()) {
            throw new ExternalServiceNotConfiguredException("OMDb is not configured: its key is missing");
        }
        OmdbTitle title = restClient.get()
                .uri("/?i={imdbId}&apikey={apiKey}", imdbId, apiKey)
                .retrieve()
                .body(OmdbTitle.class);
        if (title == null || !title.isFound()) {
            throw new ExternalServiceException("OMDb has no data for this title");
        }
        if (title.ratings() == null) {
            return List.of();
        }
        return title.ratings().stream()
                .filter(rating -> rating != null && rating.ratingSource() != null && rating.score() != null)
                .map(rating -> new CriticRating(rating.ratingSource(), rating.score(), rating.value()))
                .toList();
    }
}
