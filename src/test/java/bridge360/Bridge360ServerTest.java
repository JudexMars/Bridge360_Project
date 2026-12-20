package bridge360;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class Bridge360ServerTest {
    @Test
    void aWaitingHandlerDoesNotBlockAnotherHttpRequest(@TempDir Path dir) throws Exception {
        var server = Bridge360Server.start(0, "jdbc:h2:file:" + dir.resolve("parallel"));
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        server.http().createContext("/waiting", exchange -> {
            try (exchange) {
                entered.countDown();
                if (!release.await(10, TimeUnit.SECONDS)) {
                    exchange.sendResponseHeaders(504, -1);
                    return;
                }
                exchange.sendResponseHeaders(204, -1);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        try {
            var client = HttpClient.newHttpClient();
            var base = URI.create("http://127.0.0.1:" + server.port());
            var body = HttpResponse.BodyHandlers.discarding();
            var first = client.sendAsync(HttpRequest.newBuilder(base.resolve("/waiting")).build(), body);
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            var health = client.sendAsync(HttpRequest.newBuilder(base.resolve("/health")).build(), body);
            assertEquals(200, health.get(3, TimeUnit.SECONDS).statusCode());
            assertFalse(first.isDone());
            release.countDown();
            assertEquals(204, first.get(5, TimeUnit.SECONDS).statusCode());
        } finally {
            release.countDown();
            server.stop(0);
        }
    }

    @Test
    void healthChecksReuseAnH2SessionAndShutdownReleasesIt(@TempDir Path dir) throws Exception {
        String url = "jdbc:h2:file:" + dir.resolve("pool");
        try (var db = DriverManager.getConnection(url); var sql = db.createStatement()) {
            var server = Bridge360Server.start(0, url);
            String sessions = "SELECT SESSION_ID FROM INFORMATION_SCHEMA.SESSIONS WHERE SESSION_ID <> SESSION_ID()";
            try {
                int id;
                try (var rows = sql.executeQuery(sessions)) {
                    assertTrue(rows.next(), "Expected an idle DB connection after startup");
                    id = rows.getInt(1);
                }
                var uri = URI.create("http://127.0.0.1:" + server.port() + "/health");
                var response = HttpClient.newHttpClient().send(HttpRequest.newBuilder(uri).build(),
                        HttpResponse.BodyHandlers.discarding());
                assertEquals(200, response.statusCode());
                try (var rows = sql.executeQuery(sessions)) {
                    assertTrue(rows.next());
                    assertEquals(id, rows.getInt(1));
                    assertFalse(rows.next());
                }
            } finally {
                server.stop(0);
            }
            try (var rows = sql.executeQuery(sessions)) {
                assertFalse(rows.next());
            }
        }
    }

    @Test
    void healthChecksDatabaseAndRejectsOtherPathsAndMethods(@TempDir Path dir) throws Exception {
        String url = "jdbc:h2:file:" + dir.resolve("test");
        var server = Bridge360Server.start(0, url);
        try {
            var client = HttpClient.newHttpClient();
            var uri = URI.create("http://127.0.0.1:" + server.port() + "/health");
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
        var server = Bridge360Server.start(0, "jdbc:h2:file:" + dir.resolve("missing") + ";IFEXISTS=TRUE");
        try {
            var uri = URI.create("http://127.0.0.1:" + server.port() + "/health");
            var request = HttpRequest.newBuilder(uri).build();
            var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(503, response.statusCode());
            assertEquals("{\"error\":\"Database unavailable\"}", response.body());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void resolvesOnlyKnownRolesAndCompanies(@TempDir Path dir) throws Exception {
        var server = Bridge360Server.start(0, "jdbc:h2:file:" + dir.resolve("roles"));
        try {
            var client = HttpClient.newHttpClient();
            var uri = URI.create("http://127.0.0.1:" + server.port() + "/me");
            var request = HttpRequest.newBuilder(uri);
            var text = HttpResponse.BodyHandlers.ofString();
            assertEquals(400, client.send(request.build(), text).statusCode());
            request.setHeader("X-Role", "admin");
            assertEquals(400, client.send(request.build(), text).statusCode());
            request.setHeader("X-Role", "company");
            assertEquals(400, client.send(request.build(), text).statusCode());
            request.setHeader("X-Company-Id", "missing");
            assertEquals(400, client.send(request.build(), text).statusCode());
            request.setHeader("X-Company-Id", "77");
            assertEquals(404, client.send(request.build(), text).statusCode());
            request.setHeader("X-Company-Id", "1");
            var company = client.send(request.build(), text);
            assertEquals(200, company.statusCode());
            assertEquals("{\"role\":\"company\",\"company_id\":1}", company.body());
            request.header("X-Company-Id", "2");
            assertEquals(400, client.send(request.build(), text).statusCode());
            var recruiter = HttpRequest.newBuilder(uri).header("X-Role", "recruiter").build();
            assertEquals("{\"role\":\"recruiter\"}", client.send(recruiter, text).body());
        } finally {
            server.stop(0);
        }
    }
}
