package oto.movietracker.integrations;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restclient.test.autoconfigure.RestClientTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.client.MockRestServiceServer;

import oto.movietracker.config.RestClientConfig;
import oto.movietracker.integrations.tmdb.TmdbClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Without an access token (blank in the test profile): the API key goes into every address. */
@RestClientTest(components = TmdbClient.class, properties = "tmdb.api-key=dummy-key")
@Import(RestClientConfig.class)
@ActiveProfiles("test")
class TmdbApiKeyTest {

    @Autowired
    private TmdbClient client;

    @Autowired
    private MockRestServiceServer server;

    @Test
    void apiKeyIsInTheAddress() {
        server.expect(requestTo("http://localhost:1/movie/1?api_key=dummy-key"))
                .andExpect(headerDoesNotExist("Authorization"))
                .andRespond(withSuccess("{\"id\": 1, \"title\": \"One\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost:1/search/tv?api_key=dummy-key&query=the%20wire&page=1"))
                .andRespond(withSuccess("{\"results\": []}", MediaType.APPLICATION_JSON));

        assertThat(client.getMovie(1).title()).isEqualTo("One");
        assertThat(client.searchSeries("the wire", 1)).isEmpty();
        server.verify();
    }
}
