package oto.movietracker.integrations;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import oto.movietracker.exceptions.ExternalServiceNotConfiguredException;
import oto.movietracker.integrations.omdb.OmdbClient;
import oto.movietracker.integrations.tmdb.TmdbClient;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Without keys the clients can be created, so the application starts, but a call says what is missing. */
class MissingKeysTest {

    private static final String BASE = "http://localhost:1";

    @Test
    void callsWithoutAKeyAreRefused() {
        TmdbClient tmdb = new TmdbClient(RestClient.builder(), BASE, "", " ");
        OmdbClient omdb = new OmdbClient(RestClient.builder(), BASE, "");

        assertThatThrownBy(() -> tmdb.getMovie(1)).isInstanceOf(ExternalServiceNotConfiguredException.class);
        assertThatThrownBy(() -> tmdb.searchSeries("dark", 1))
                .isInstanceOf(ExternalServiceNotConfiguredException.class);
        assertThatThrownBy(() -> omdb.getRatings("tt1375666"))
                .isInstanceOf(ExternalServiceNotConfiguredException.class);
    }
}
