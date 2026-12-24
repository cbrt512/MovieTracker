package oto.movietracker.integrations.tmdb;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import oto.movietracker.exceptions.ExternalServiceException;
import oto.movietracker.exceptions.ExternalServiceNotConfiguredException;

import java.util.List;

/**
 * Calls TMDB, where films and series come from. The exceptions of {@code RestClient} go out as they are:
 * {@code @Retryable} must see them, to try once more after a timeout, a 429 or a 5xx.
 */
@Component
@Retryable(maxRetries = 1, delay = 500, includes = {ResourceAccessException.class,
        HttpServerErrorException.class, HttpClientErrorException.TooManyRequests.class})
public class TmdbClient {

    private final RestClient restClient;
    private final boolean configured;

    /** TMDB takes either an access token in a header or an API key in the address; the token wins. */
    public TmdbClient(RestClient.Builder builder,
                      @Value("${tmdb.base-url}") String baseUrl,
                      @Value("${tmdb.access-token}") String accessToken,
                      @Value("${tmdb.api-key}") String apiKey) {
        if (!accessToken.isBlank()) {
            builder.baseUrl(baseUrl).defaultHeaders(headers -> headers.setBearerAuth(accessToken));
        } else {
            // Parameters of the base address are part of every call
            builder.baseUrl(baseUrl + "?api_key=" + apiKey);
        }
        this.restClient = builder.build();
        this.configured = !accessToken.isBlank() || !apiKey.isBlank();
    }

    /** {@code page} starts from 1; a page has 20 titles. */
    public List<TmdbSearchResult> searchMovies(String query, int page) {
        return get("/search/movie?query={query}&page={page}", TmdbSearchPage.class, query, page).results();
    }

    public List<TmdbSearchResult> searchSeries(String query, int page) {
        return get("/search/tv?query={query}&page={page}", TmdbSearchPage.class, query, page).results();
    }

    public TmdbMovie getMovie(int tmdbId) {
        return checkRequiredFields(get("/movie/{id}", TmdbMovie.class, tmdbId));
    }

    /** With the external ids, as TMDB gives the IMDb id of a series only on request. */
    public TmdbSeries getSeries(int tmdbId) {
        return checkRequiredFields(get("/tv/{id}?append_to_response=external_ids", TmdbSeries.class, tmdbId));
    }

    /** Without these two we cannot save a title. Everything else may be missing. */
    private static <T extends TmdbTitle> T checkRequiredFields(T title) {
        if (title.id() == null || title.title() == null) {
            throw new ExternalServiceException("TMDB sent a title without id or name");
        }
        return title;
    }

    private <T> T get(String path, Class<T> type, Object... values) {
        if (!configured) {
            throw new ExternalServiceNotConfiguredException("TMDB is not configured: its key is missing");
        }
        T answer = restClient.get().uri(path, values).retrieve().body(type);
        if (answer == null) {
            throw new ExternalServiceException("TMDB sent an empty answer");
        }
        return answer;
    }
}
