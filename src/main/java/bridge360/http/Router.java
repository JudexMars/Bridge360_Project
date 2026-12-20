package bridge360.http;

import bridge360.domain.Actor;
import bridge360.domain.BusinessException;
import bridge360.db.Database;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class Router implements HttpHandler {
    private static final int MAX_BODY_BYTES = 1024 * 1024;
    private static final System.Logger LOG = System.getLogger(Router.class.getName());

    @FunctionalInterface
    public interface Handler {
        Response handle(Connection connection, Request request) throws SQLException;
    }

    private final Database database;
    private final Map<String, Route> routes = new LinkedHashMap<>();

    public Router(Database database) {
        this.database = database;
    }

    /** Register before starting the server. Templates support one numeric {id} segment. */
    public void add(String method, String path, Handler handler) {
        if (path.equals("/health")) {
            throw new IllegalArgumentException("Reserved route: /health");
        }
        var route = routes.computeIfAbsent(path, Route::new);
        if (route.methods.putIfAbsent(method, handler) != null) {
            throw new IllegalArgumentException("Duplicate route: " + method + " " + path);
        }
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            Encoded response;
            try {
                response = dispatch(exchange);
            } catch (ApiException e) {
                response = error(e.status(), e.getMessage());
            } catch (BusinessException e) {
                int status = switch (e.kind()) {
                    case INVALID -> 400;
                    case FORBIDDEN -> 403;
                    case NOT_FOUND -> 404;
                    case CONFLICT -> 409;
                };
                response = error(status, e.getMessage());
            } catch (SQLException e) {
                if ("23505".equals(e.getSQLState())) {
                    response = error(409, "Record already exists");
                } else {
                    LOG.log(System.Logger.Level.ERROR, "SQL failure, SQLState={0}", e.getSQLState());
                    response = error(500, "Database operation failed");
                }
            } catch (RuntimeException e) {
                LOG.log(System.Logger.Level.ERROR, "Request failed", e);
                response = error(500, "Internal server error");
            }

            exchange.getResponseHeaders().set("Content-Type", response.contentType() + "; charset=utf-8");
            if (response.contentType().equals("text/csv")) {
                exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=applications.csv");
            }
            exchange.sendResponseHeaders(response.status(), response.bytes().length);
            exchange.getResponseBody().write(response.bytes());
        }
    }

    private Encoded dispatch(HttpExchange exchange) throws IOException, SQLException {
        String path = exchange.getRequestURI().getRawPath();
        String method = exchange.getRequestMethod();
        if (path.equals("/health")) {
            if (!method.equals("GET")) {
                return methodNotAllowed(exchange, "GET");
            }
            readBody(exchange);
            return database.isReady() ? encode(200, Map.of("status", "ok"))
                    : error(503, "Database unavailable");
        }

        Route exact = routes.get(path);
        for (var route : exact == null ? routes.values() : List.of(exact)) {
            var match = route.pattern.matcher(path);
            if (!match.matches()) {
                continue;
            }
            Handler handler = route.methods.get(method);
            if (handler == null) {
                return methodNotAllowed(exchange, String.join(", ", route.methods.keySet()));
            }

            Long id = match.groupCount() == 0 ? null : Request.positiveId(match.group(1), "id");
            byte[] body = readBody(exchange);
            return database.transaction(connection -> {
                Actor actor = ActorResolver.resolve(exchange.getRequestHeaders(), connection);
                Response response = handler.handle(connection, new Request(actor, id, body));
                // A serialization failure must roll back the mutation too.
                return encode(response.status(), response.body());
            });
        }
        return error(404, "Route not found");
    }

    private static byte[] readBody(HttpExchange exchange) throws IOException {
        byte[] body = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            throw new ApiException(413, "Request body too large");
        }
        if (exchange.getRequestMethod().equals("GET")) {
            Request.requireNoFields(body);
        }
        return body;
    }

    private Encoded methodNotAllowed(HttpExchange exchange, String allowed) {
        exchange.getResponseHeaders().set("Allow", allowed);
        return error(405, "Method not allowed");
    }

    private record Encoded(int status, String contentType, byte[] bytes) {}

    private Encoded error(int status, String message) {
        return encode(status, Map.of("error", message));
    }

    private Encoded encode(int status, Object body) {
        if (body instanceof Response.Csv csv) {
            return new Encoded(status, "text/csv", csv.content().getBytes(StandardCharsets.UTF_8));
        }
        try {
            return new Encoded(status, "application/json", Request.JSON.writeValueAsBytes(body));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize response", e);
        }
    }

    private static final class Route {
        final Pattern pattern;
        final Map<String, Handler> methods = new LinkedHashMap<>();

        Route(String template) {
            String[] parts = template.split("\\{id}", -1);
            if (parts.length > 2) {
                throw new IllegalArgumentException("Only one {id} supported: " + template);
            }
            pattern = Pattern.compile(Pattern.quote(parts[0])
                    + (parts.length == 2 ? "([^/]+)" + Pattern.quote(parts[1]) : ""));
        }
    }
}
