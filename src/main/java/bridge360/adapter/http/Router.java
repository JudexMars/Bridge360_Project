package bridge360.adapter.http;

import bridge360.application.HiringApplication;
import bridge360.application.port.StorageException;
import bridge360.domain.Actor;
import bridge360.domain.BusinessException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static bridge360.adapter.http.HttpResponseWriter.*;

public final class Router implements HttpHandler {
    private static final int MAX_BODY_BYTES = 1024 * 1024;

    @FunctionalInterface
    interface Handler {
        Response handle(HiringApplication.Services services, Request request);
    }

    private final HiringApplication application;
    private final Map<String, Route> routes = new LinkedHashMap<>(24);

    public Router(HiringApplication application) {
        this.application = application;
    }

    /** Register before starting the server. Templates support one numeric {id} segment. */
    void add(String method, String path, Handler handler) {
        if ("/health".equals(path)) {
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
            send(exchange, prepareResponse(exchange));
        }
    }

    private Encoded prepareResponse(HttpExchange exchange) throws IOException {
        try {
            return dispatch(exchange);
        } catch (ApiException failure) {
            return error(failure.status(), failure.getMessage());
        } catch (BusinessException failure) {
            return HttpErrorHandler.businessError(failure);
        } catch (StorageException failure) {
            return HttpErrorHandler.storageError(failure);
        } catch (RuntimeException failure) {
            return HttpErrorHandler.internalError(failure);
        }
    }

    private Encoded dispatch(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getRawPath();
        String method = exchange.getRequestMethod();
        if ("/health".equals(path)) {
            if (!"GET".equals(method)) {
                return methodNotAllowed(exchange, "GET");
            }
            readBody(exchange);
            return application.isReady() ? encode(200, Map.of("status", "ok"))
                    : error(503, "Database unavailable");
        }

        Route exact = routes.get(path);
        for (var route : exact == null ? routes.values() : List.of(exact)) {
            var match = route.pattern.matcher(path);
            if (match.matches()) {
                return handleRoute(exchange, route, match);
            }
        }
        return error(404, "Route not found");
    }

    private Encoded handleRoute(HttpExchange exchange, Route route, Matcher match) throws IOException {
        Handler handler = route.methods.get(exchange.getRequestMethod());
        if (handler == null) {
            return methodNotAllowed(exchange, String.join(", ", route.methods.keySet()));
        }

        Long id = match.groupCount() == 0 ? null : Request.positiveId(match.group(1), "id");
        byte[] body = readBody(exchange);
        Actor actor = ActorResolver.resolve(exchange.getRequestHeaders());
        return application.execute(actor, services -> {
            Response response = handler.handle(services, new Request(actor, id, body));
            // A serialization failure must roll back the mutation too.
            return encode(response.status(), response.body());
        });
    }

    private static byte[] readBody(HttpExchange exchange) throws IOException {
        byte[] body = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            throw new ApiException(413, "Request body too large");
        }
        if ("GET".equals(exchange.getRequestMethod())) {
            Request.requireNoFields(body);
        }
        return body;
    }

    private static Encoded methodNotAllowed(HttpExchange exchange, String allowed) {
        exchange.getResponseHeaders().set("Allow", allowed);
        return error(405, "Method not allowed");
    }

    private static final class Route {
        private static final Pattern ID = Pattern.compile(Pattern.quote("{id}"));
        final Pattern pattern;
        final Map<String, Handler> methods = new LinkedHashMap<>(2);

        Route(String template) {
            String[] parts = ID.split(template, -1);
            if (parts.length > 2) {
                throw new IllegalArgumentException("Only one {id} supported: " + template);
            }
            pattern = Pattern.compile(Pattern.quote(parts[0])
                    + (parts.length == 2 ? "([^/]+)" + Pattern.quote(parts[1]) : ""));
        }
    }
}
