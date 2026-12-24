package oto.movietracker.integrations;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.autoconfigure.HttpClientAutoConfiguration;
import org.springframework.boot.http.client.autoconfigure.imperative.ImperativeHttpClientAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import oto.movietracker.integrations.tvmaze.TvMazeClient;

import java.net.ServerSocket;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The timeout properties reach the real HTTP client. {@code @RestClientTest} would replace that client. */
@SpringBootTest(properties = "spring.http.clients.read-timeout=300ms", classes = {
        HttpClientAutoConfiguration.class, ImperativeHttpClientAutoConfiguration.class, RestClientAutoConfiguration.class})
@ActiveProfiles("test")
class TimeoutTest {

    @Autowired
    private RestClient.Builder builder;

    @Autowired
    private HttpClientSettings settings;

    @Test
    void serverThatNeverAnswersGivesATimeout() throws Exception {
        assertThat(settings.connectTimeout()).isEqualTo(Duration.ofSeconds(2));

        // The operating system accepts the connection, but nobody reads or answers
        try (ServerSocket silentServer = new ServerSocket(0)) {
            TvMazeClient client = new TvMazeClient(builder, "http://localhost:" + silentServer.getLocalPort());

            assertThatThrownBy(() -> client.getShow(1)).isInstanceOf(ResourceAccessException.class);
        }
    }
}
