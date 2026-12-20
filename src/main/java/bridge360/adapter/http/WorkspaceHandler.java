package bridge360.adapter.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.util.Map;

public final class WorkspaceHandler implements HttpHandler {
    private record Asset(String filename, String contentType) {}

    private static final Map<String, Asset> ASSETS = Map.of(
            "/ui/", new Asset("index.html", "text/html; charset=utf-8"),
            "/ui/workspace.css", new Asset("workspace.css", "text/css; charset=utf-8"),
            "/ui/workspace.js", new Asset("workspace.js", "text/javascript; charset=utf-8"),
            "/ui/FiraSans-Regular.ttf", new Asset("FiraSans-Regular.ttf", "font/ttf"),
            "/ui/FiraSansCondensed-Medium.ttf", new Asset("FiraSansCondensed-Medium.ttf", "font/ttf"),
            "/ui/OFL.txt", new Asset("OFL.txt", "text/plain; charset=utf-8"));

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            Asset asset = ASSETS.get(exchange.getRequestURI().getRawPath());
            if (asset == null) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            String method = exchange.getRequestMethod();
            if (!method.equals("GET") && !method.equals("HEAD")) {
                exchange.getResponseHeaders().set("Allow", "GET, HEAD");
                exchange.sendResponseHeaders(405, -1);
                return;
            }
            try (var resource = WorkspaceHandler.class.getResourceAsStream("/ui/" + asset.filename())) {
                if (resource == null) {
                    exchange.sendResponseHeaders(500, -1);
                    return;
                }
                byte[] bytes = resource.readAllBytes();
                var headers = exchange.getResponseHeaders();
                headers.set("Content-Type", asset.contentType());
                headers.set("Content-Length", Integer.toString(bytes.length));
                headers.set("Content-Security-Policy",
                        "default-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'");
                exchange.sendResponseHeaders(200, method.equals("HEAD") ? -1 : bytes.length);
                if (method.equals("GET")) {
                    exchange.getResponseBody().write(bytes);
                }
            }
        }
    }
}
