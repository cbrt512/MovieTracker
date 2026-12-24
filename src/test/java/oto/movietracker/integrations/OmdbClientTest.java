package oto.movietracker.integrations;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restclient.test.autoconfigure.RestClientTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseActions;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;

import oto.movietracker.config.RestClientConfig;
import oto.movietracker.dto.CriticRating;
import oto.movietracker.entities.enums.RatingSource;
import oto.movietracker.exceptions.ExternalServiceException;
import oto.movietracker.integrations.omdb.OmdbClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@RestClientTest(components = OmdbClient.class, properties = "omdb.api-key=dummy-key")
@Import(RestClientConfig.class)
@ActiveProfiles("test")
class OmdbClientTest {

    private static final String ID = "tt1375666";

    @Autowired
    private OmdbClient client;

    @Autowired
    private MockRestServiceServer server;

    @Test
    void scoresAreOnOneScale() {
        answer("""
                {"Title": "Inception", "Response": "True", "Ratings": [
                  {"Source": "Internet Movie Database", "Value": "8.8/10"},
                  {"Source": "Rotten Tomatoes", "Value": "94%"},
                  {"Source": "Metacritic", "Value": "82/100"}]}""");

        assertThat(client.getRatings(ID)).containsExactly(
                new CriticRating(RatingSource.IMDB, 88, "8.8/10"),
                new CriticRating(RatingSource.ROTTEN_TOMATOES, 94, "94%"),
                new CriticRating(RatingSource.METACRITIC, 82, "82/100"));
    }

    @Test
    void scoresWithoutAValueAndUnknownSourcesAreSkipped() {
        answer("""
                {"Response": "True", "Ratings": [
                  {"Source": "Internet Movie Database", "Value": "N/A"},
                  {"Source": "Another site", "Value": "50%"}]}""");

        assertThat(client.getRatings(ID)).isEmpty();
    }

    @Test
    void scoresAbove100AndNullRatingsAreSkipped() {
        answer("""
                {"Response": "True", "Ratings": [
                  null,
                  {"Source": "Internet Movie Database", "Value": "88/10"},
                  {"Source": "Rotten Tomatoes", "Value": "99999999999%"},
                  {"Source": "Metacritic", "Value": "100/100"}]}""");

        assertThat(client.getRatings(ID))
                .containsExactly(new CriticRating(RatingSource.METACRITIC, 100, "100/100"));
    }

    @Test
    void errorWithStatus200IsStillAnError() {
        answer("""
                {"Response": "False", "Error": "Incorrect IMDb ID."}""");

        assertThatThrownBy(() -> client.getRatings(ID)).isInstanceOf(ExternalServiceException.class);
    }

    @Test
    void refusedKeyIsNotRetriedAndABrokenServerIs() {
        expectCalls(1).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        assertThatThrownBy(() -> client.getRatings(ID)).isInstanceOf(HttpClientErrorException.Unauthorized.class);
        server.verify();

        server.reset();
        expectCalls(2).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        assertThatThrownBy(() -> client.getRatings(ID)).isInstanceOf(HttpServerErrorException.class);
        server.verify();
    }

    private void answer(String json) {
        expectCalls(1).andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    private ResponseActions expectCalls(int number) {
        return server.expect(times(number), requestTo("http://localhost:1/?i=" + ID + "&apikey=dummy-key"));
    }
}
