package oto.movietracker.controllers;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import oto.movietracker.AbstractIntegrationTest;

import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/** Needs a real server: only Tomcat forwards a refused request to /error, MockMvc does not. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ErrorPageControllerTest extends AbstractIntegrationTest {

    @LocalServerPort
    private int port;

    /** What Postman sends while its variable for the user id is still empty. */
    @Test
    void urlRefusedByTheFirewallGives400WithOurBody() throws Exception {
        HttpResponse<String> response = send("/api/users//role");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json");
        assertThat(JsonPath.<String>read(response.body(), "$.title")).isEqualTo("Bad Request");
        assertThat(JsonPath.<String>read(response.body(), "$.message")).isEqualTo("The request was refused");
        assertThat(JsonPath.<Integer>read(response.body(), "$.status")).isEqualTo(400);
        assertThat(JsonPath.<String>read(response.body(), "$.path")).isEqualTo("/api/users//role");
    }

    @Test
    void openingTheErrorPageDirectlyGives404() throws Exception {
        HttpResponse<String> response = send("/error");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(JsonPath.<String>read(response.body(), "$.message")).isEqualTo("No such endpoint");
    }

    /** The answer comes from our exception handler. Java's HttpClient refuses this address, so we write to the socket. */
    @Test
    void brokenPercentSignInAParameterGives400() throws Exception {
        try (Socket socket = new Socket("localhost", port)) {
            socket.getOutputStream().write("""
                    GET /api/media?title=%zz HTTP/1.1\r
                    Host: localhost\r
                    Connection: close\r
                    \r
                    """.getBytes());
            String answer = new String(socket.getInputStream().readAllBytes());

            assertThat(answer).startsWith("HTTP/1.1 400");
            assertThat(answer).contains("\"message\":\"The parameters of the request cannot be read\"");
        }
    }

    private HttpResponse<String> send(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method("PATCH", HttpRequest.BodyPublishers.noBody())
                .header("Accept", "application/xml")
                .build();
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }
}
