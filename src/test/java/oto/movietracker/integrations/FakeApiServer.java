package oto.movietracker.integrations;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A small web server that plays TMDB, OMDb and TVmaze: the whole application can call it through its real HTTP client.
 * Every address without an answer gives 404.
 */
public class FakeApiServer {

    private record Answer(int status, String json) {
    }

    private final Map<String, Answer> answers = new ConcurrentHashMap<>();
    private final HttpServer server;

    public FakeApiServer() {
        try {
            // Port 0: the operating system chooses a free one
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        server.createContext("/", this::handle);
        server.start();
    }

    public String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    /** The path is without the parameters, e.g. /tmdb/movie/603. */
    public void answer(String path, int status, String json) {
        answers.put(path, new Answer(status, json));
    }

    public void clear() {
        answers.clear();
    }

    private void handle(HttpExchange exchange) throws IOException {
        Answer answer = answers.getOrDefault(exchange.getRequestURI().getPath(), new Answer(404, "{}"));
        byte[] body = answer.json().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        // For this server -1 means "no body"
        exchange.sendResponseHeaders(answer.status(), body.length == 0 ? -1 : body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }
}
