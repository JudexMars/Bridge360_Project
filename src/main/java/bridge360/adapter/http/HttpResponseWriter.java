package bridge360.adapter.http;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

final class HttpResponseWriter {
    record Encoded(int status, String contentType, byte[] bytes) {}

    private HttpResponseWriter() {}

    static Encoded error(int status, String message) {
        return encode(status, Map.of("error", message));
    }

    static Encoded encode(int status, Object body) {
        if (body instanceof Response.Csv csv) {
            return new Encoded(status, "text/csv", csv.content().getBytes(StandardCharsets.UTF_8));
        }
        try {
            return new Encoded(status, "application/json", Request.JSON.writeValueAsBytes(body));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize response", e);
        }
    }

    static void send(HttpExchange exchange, Encoded response) throws IOException {
        var headers = exchange.getResponseHeaders();
        headers.set("Content-Type", response.contentType() + "; charset=utf-8");
        if ("text/csv".equals(response.contentType())) {
            headers.set("Content-Disposition", "attachment; filename=applications.csv");
        }
        exchange.sendResponseHeaders(response.status(), response.bytes().length);
        exchange.getResponseBody().write(response.bytes());
    }
}
