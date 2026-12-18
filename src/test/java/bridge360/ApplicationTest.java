package bridge360;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.*;

class ApplicationTest {
    @Test
    void healthChecksDatabaseAndRejectsOtherPathsAndMethods(@TempDir Path dir) throws Exception {
        String url = "jdbc:h2:file:" + dir.resolve("test");
        var server = Application.start(0, url);
        try {
            var client = HttpClient.newHttpClient();
            var uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/health");
            var get = HttpRequest.newBuilder(uri).build();
            var response = client.send(get, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode());
            assertEquals("{\"status\":\"ok\"}", response.body());
            try (var db = DriverManager.getConnection(url + ";IFEXISTS=TRUE")) {
                assertTrue(db.isValid(1));
            }
            var other = HttpRequest.newBuilder(uri.resolve("/health-extra")).build();
            assertEquals(404, client.send(other, HttpResponse.BodyHandlers.discarding()).statusCode());
            var post = HttpRequest.newBuilder(uri).POST(HttpRequest.BodyPublishers.noBody()).build();
            assertEquals(405, client.send(post, HttpResponse.BodyHandlers.discarding()).statusCode());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void healthFailsWhenDatabaseDoesNotExist(@TempDir Path dir) throws Exception {
        var server = Application.start(0, "jdbc:h2:file:" + dir.resolve("missing") + ";IFEXISTS=TRUE");
        try {
            var uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/health");
            var request = HttpRequest.newBuilder(uri).build();
            var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(503, response.statusCode());
            assertEquals("{\"error\":\"Database unavailable\"}", response.body());
        } finally {
            server.stop(0);
        }
    }
}
