package bridge360.adapter.http;

import bridge360.adapter.jdbc.Database;
import bridge360.application.HiringApplication;
import bridge360.application.VacancyService.NewVacancy;
import bridge360.domain.matching.RuleBasedCandidateMatcher;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.Map;

import static bridge360.domain.Actor.Role.COMPANY;
import static org.junit.jupiter.api.Assertions.*;

class RouterTest {
    private final HttpClient client = HttpClient.newHttpClient();
    private HttpServer server;
    private URI base;
    private Database db;

    private record Input(int yearsOfExperience) {}

    @BeforeEach
    void start(@TempDir Path directory) throws Exception {
        db = new Database("jdbc:h2:file:" + directory.resolve("test"));
        var router = new Router(new HiringApplication(db, new RuleBasedCandidateMatcher()));
        router.add("POST", "/test/{id}/echo", (services, request) -> {
            request.actor().requireRole(COMPANY);
            request.actor().requireCompanyAccess(request.id());
            Input input = request.body(Input.class);
            return Response.created(Map.of("years", input.yearsOfExperience()));
        });
        router.add("GET", "/test/{id}/echo", (services, request) -> Response.ok(request.id()));
        router.add("GET", "/test/latest/echo", (services, request) -> Response.ok("latest"));
        var vacancy = new NewVacancy("Developer", "Java", 0, BigDecimal.TEN);
        router.add("POST", "/test/conflict", (services, request) -> {
            services.vacancies().createVacancy(vacancy);
            throw new ApiException(409, "Conflict");
        });
        router.add("GET", "/test/failure", (services, request) -> {
            throw new IllegalStateException("Internal details");
        });
        router.add("POST", "/test/invalid-response", (services, request) -> {
            services.vacancies().createVacancy(vacancy);
            return new Response(403, "invalid response");
        });
        router.add("POST", "/test/serialization", (services, request) -> {
            services.vacancies().createVacancy(vacancy);
            return Response.ok(new BrokenResponse());
        });
        router.add("GET", "/test/vacancies", (services, request) -> Response.ok(services.vacancies().listVacancies()));
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", router);
        server.start();
        base = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stop() {
        server.stop(0);
        db.close();
    }

    @Test
    void routesByMethodAndFullPath() throws Exception {
        var created = post("/test/2/echo", "{\"years_of_experience\":4}");
        assertEquals(201, created.statusCode());
        assertEquals("{\"years\":4}", created.body());
        assertEquals("application/json; charset=utf-8", created.headers().firstValue("Content-Type").orElseThrow());

        var get = send(request("/test/23/echo?ignored=1").GET());
        assertEquals(200, get.statusCode());
        assertEquals("23", get.body());
        assertEquals(404, send(request("/test/2/echo/extra")).statusCode());
        assertEquals(404, send(request("/test/2%2Fecho")).statusCode());
        var wrongMethod = send(request("/test/2/echo").DELETE());
        assertEquals(405, wrongMethod.statusCode());
        assertTrue(wrongMethod.headers().firstValue("Allow").orElseThrow().contains("POST"));
        assertTrue(wrongMethod.headers().firstValue("Allow").orElseThrow().contains("GET"));
    }

    @Test
    void exactRoutesTakePrecedenceOverVariableSegments() throws Exception {
        var exact = send(request("/test/latest/echo"));
        assertEquals(200, exact.statusCode());
        assertEquals("\"latest\"", exact.body());
        assertEquals(405, post("/test/latest/echo", "").statusCode());
    }

    @Test
    void rejectsIncorrectRoleAndOtherCompany() throws Exception {
        assertEquals(403, send(request("/test/2/echo").POST(HttpRequest.BodyPublishers.noBody())).statusCode());
        assertEquals(403, post("/test/1/echo", "{\"years_of_experience\":1}").statusCode());
    }

    @Test
    void invalidIdOrJsonReturnsBadRequest() throws Exception {
        for (String id : new String[]{"0", "-1", "abc", "9223372036854775808"}) {
            assertEquals(400, send(request("/test/" + id + "/echo")).statusCode(), id);
        }
        for (String json : new String[]{"", "{", "null", "{}", "{\"years_of_experience\":1.5}",
                "{\"years_of_experience\":null}", "{\"years_of_experience\":2} {}"}) {
            assertEquals(400, post("/test/2/echo", json).statusCode(), json);
        }
    }

    public static final class BrokenResponse {
        @JsonProperty("value")
        public String getValue() {
            throw new IllegalStateException("Serialization failed");
        }
    }

    @Test
    void invalidResponsesAndSerializationFailuresRollBackTheInsert() throws Exception {
        assertEquals(500, post("/test/invalid-response", "").statusCode());
        assertEquals(500, post("/test/serialization", "").statusCode());
        assertEquals("[]", send(request("/test/vacancies")).body());
    }

    @Test
    void conflictRollsBackBeforeResponseAndUnexpectedErrorsStayPrivate() throws Exception {
        var response = post("/test/conflict", "");
        assertEquals(409, response.statusCode());
        assertEquals("{\"error\":\"Conflict\"}", response.body());
        assertEquals("[]", send(request("/test/vacancies")).body());
        var failure = send(request("/test/failure"));
        assertEquals(500, failure.statusCode());
        assertFalse(failure.body().contains("Internal details"));
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(base.resolve(path)).header("X-Role", "recruiter");
    }

    private HttpResponse<String> post(String path, String json) throws Exception {
        return send(HttpRequest.newBuilder(base.resolve(path))
                .header("X-Role", "company").header("X-Company-Id", "2")
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(json)));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
