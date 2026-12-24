package oto.movietracker.integrations;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restclient.test.autoconfigure.RestClientTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;

import oto.movietracker.config.RestClientConfig;
import oto.movietracker.integrations.tvmaze.TvMazeClient;
import oto.movietracker.integrations.tvmaze.TvMazeShow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@RestClientTest(TvMazeClient.class)
@Import(RestClientConfig.class)
@ActiveProfiles("test")
class TvMazeClientTest {

    private static final String SHOW = "http://localhost:1/shows/1?embed=nextepisode";

    @Autowired
    private TvMazeClient client;

    @Autowired
    private MockRestServiceServer server;

    @Test
    void seriesIsFoundByItsImdbId() {
        server.expect(requestTo("http://localhost:1/lookup/shows?imdb=tt0903747"))
                .andRespond(withSuccess("{\"id\": 169, \"network\": {\"name\": \"AMC\"}}", MediaType.APPLICATION_JSON));

        TvMazeShow show = client.findByImdbId("tt0903747");

        assertThat(show.id()).isEqualTo(169);
        assertThat(show.networkName()).isEqualTo("AMC");
    }

    @Test
    void runningSeriesHasItsNextEpisode() {
        answer("""
                {"id": 1, "network": null, "webChannel": {"id": 1, "name": "Netflix"},
                 "_embedded": {"nextepisode": {"name": "Pilot", "season": 1, "airdate": "2027-01-15"}}}""");

        TvMazeShow show = client.getShow(1);

        assertThat(show.networkName()).isEqualTo("Netflix");
        assertThat(show.nextEpisode().name()).isEqualTo("Pilot");
        assertThat(show.nextEpisode().airdate()).isEqualTo("2027-01-15");
    }

    @Test
    void endedSeriesHasNoNextEpisode() {
        answer("""
                {"id": 1, "network": null, "webChannel": null}""");

        TvMazeShow show = client.getShow(1);

        assertThat(show.nextEpisode()).isNull();
        assertThat(show.networkName()).isNull();
    }

    @Test
    void unknownSeriesIsNotRetriedAndABrokenServerIs() {
        server.expect(times(1), requestTo(SHOW)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> client.getShow(1)).isInstanceOf(HttpClientErrorException.NotFound.class);
        server.verify();

        server.reset();
        server.expect(times(2), requestTo(SHOW)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        assertThatThrownBy(() -> client.getShow(1)).isInstanceOf(HttpServerErrorException.class);
        server.verify();
    }

    private void answer(String json) {
        server.expect(requestTo(SHOW)).andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }
}
