package bridge360;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

abstract class ApiTest {
    // Fixture IDs follow the assignment: Alpha and Beta, then Ivan, Anna and Oleg.
    static final int RECRUITER = 0;
    static final int C1 = 1;
    static final int C2 = 2;
    static final String V1 = """
            {"title":"Java-разработчик","specialization":" Java ","min_experience_years":3,"salary_budget_max":200000}
            """;
    private static final String V2 = """
            {"title":"QA-инженер","specialization":"QA","min_experience_years":2,"salary_budget_max":150000}
            """;
    static final String K1 = """
            {"name":"Иван","specialization":"java","experience_years":4,"salary_expectation":180000}
            """;
    private static final String K2 = """
            {"name":"Анна","specialization":"Java","experience_years":1,"salary_expectation":190000}
            """;
    private static final String K3 = """
            {"name":"Олег","specialization":"QA","experience_years":1,"salary_expectation":230000}
            """;

    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();
    private Bridge360Server.Running server;
    private URI base;
    @TempDir Path dir;

    String jdbcUrl() {
        return "jdbc:h2:file:" + dir.resolve("hiring");
    }

    @BeforeEach
    void start() throws Exception {
        server = Bridge360Server.start(0, jdbcUrl());
        base = URI.create("http://127.0.0.1:" + server.port());
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    void seed() throws Exception {
        post(C1, "/vacancies", V1, 201);
        post(C2, "/vacancies", V2, 201);
        for (String body : new String[]{K1, K2, K3}) {
            post(RECRUITER, "/candidates", body, 201);
        }
    }

    JsonNode get(int actor, String path, int status) throws Exception {
        return call(actor, "GET", path, "", status);
    }

    JsonNode post(int actor, String path, String body, int status) throws Exception {
        return call(actor, "POST", path, body, status);
    }

    JsonNode call(int actor, String method, String path, String body, int status) throws Exception {
        var response = send(actor, method, path, body);
        assertEquals(status, response.statusCode(), method + " " + path + " " + response.body());
        JsonNode result = json.readTree(response.body());
        if (status >= 400) {
            assertFalse(result.path("error").asText().isBlank());
        }
        return result;
    }

    HttpResponse<String> send(int actor, String method, String path, String body) throws Exception {
        var request = HttpRequest.newBuilder(base.resolve(path))
                .header("Content-Type", "application/json")
                .header("X-Role", actor == RECRUITER ? "recruiter" : "company")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (actor != RECRUITER) {
            request.header("X-Company-Id", Integer.toString(actor));
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
