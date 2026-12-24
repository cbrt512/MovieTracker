package oto.movietracker.integrations.tvmaze;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import oto.movietracker.exceptions.ExternalServiceException;

/** Calls TVmaze, which knows the network and the next episode of a series. It needs no key. Retry as in {@code TmdbClient}. */
@Component
@Retryable(maxRetries = 1, delay = 500, includes = {ResourceAccessException.class,
        HttpServerErrorException.class, HttpClientErrorException.TooManyRequests.class})
public class TvMazeClient {

    private final RestClient restClient;

    public TvMazeClient(RestClient.Builder builder, @Value("${tvmaze.base-url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    /** Finds a series, mostly for its TVmaze id: the next episode is only in {@link #getShow}. Unknown: 404. */
    public TvMazeShow findByImdbId(String imdbId) {
        return get("/lookup/shows?imdb={imdbId}", imdbId);
    }

    public TvMazeShow getShow(int tvmazeId) {
        return get("/shows/{id}?embed=nextepisode", tvmazeId);
    }

    private TvMazeShow get(String path, Object value) {
        TvMazeShow show = restClient.get().uri(path, value).retrieve().body(TvMazeShow.class);
        if (show == null || show.id() == null) {
            throw new ExternalServiceException("TVmaze sent an answer without a series");
        }
        return show;
    }
}
