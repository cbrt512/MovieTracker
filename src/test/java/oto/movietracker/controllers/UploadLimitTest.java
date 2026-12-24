package oto.movietracker.controllers;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;

import oto.movietracker.AbstractIntegrationTest;
import oto.movietracker.entities.enums.Role;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tomcat reads the form data and checks its size. MockMvc does not use Tomcat,
 * so these tests start a real server and send real requests.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class UploadLimitTest extends AbstractIntegrationTest {

    private static final int MEGABYTE = 1024 * 1024;

    @Value("${local.server.port}")
    private int port;

    @Test
    void fileOverTheLimitGives413WithOurBody() throws Exception {
        String token = bearer(createUser(Role.USER));

        // Over the limit of the file, then also over the limit of the whole request
        assertTooBig(upload(token, formData(2 * MEGABYTE + 1)));
        assertTooBig(upload(token, formData(5 * MEGABYTE)));
        // Exactly 2 MB passes the size check, but zeros are no image
        assertThat(upload(token, formData(2 * MEGABYTE)).statusCode()).isEqualTo(415);
    }

    @Test
    void brokenFormDataGives400() throws Exception {
        String token = bearer(createUser(Role.USER));

        HttpResponse<String> answer = upload(token, "--limit\r\nContent-Dispo".getBytes());

        assertThat(answer.statusCode()).isEqualTo(400);
        assertThat(answer.body()).contains("\"message\":\"The form data cannot be read\"");
    }

    private void assertTooBig(HttpResponse<String> answer) {
        assertThat(answer.statusCode()).isEqualTo(413);
        assertThat(answer.body()).contains("\"status\":413", "\"path\":\"/api/users/me/image\"");
    }

    private HttpResponse<String> upload(String token, byte[] body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/users/me/image"))
                .header(HttpHeaders.AUTHORIZATION, token)
                .header(HttpHeaders.CONTENT_TYPE, "multipart/form-data; boundary=limit")
                .PUT(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }

    /** A form with one file of zeros, as a browser or Postman sends it. */
    private byte[] formData(int fileSize) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write("""
                --limit\r
                Content-Disposition: form-data; name="file"; filename="avatar.png"\r
                Content-Type: image/png\r
                \r
                """.getBytes());
        body.write(new byte[fileSize]);
        body.write("\r\n--limit--\r\n".getBytes());
        return body.toByteArray();
    }
}
