package bridge360;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;

public final class Application {
    private static final ObjectMapper JSON = new ObjectMapper();

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("BRIDGE360_PORT", "8080"));
        var server = start(port, "jdbc:h2:file:./data/bridge360");
        Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(1)));
        System.out.println("http://127.0.0.1:" + server.getAddress().getPort() + "/health");
    }

    static HttpServer start(int port, String jdbcUrl) throws IOException {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                if (!exchange.getRequestURI().getPath().equals("/health")) {
                    respond(exchange, 404, Map.of("error", "Route not found"));
                } else if (!exchange.getRequestMethod().equals("GET")) {
                    exchange.getResponseHeaders().set("Allow", "GET");
                    respond(exchange, 405, Map.of("error", "Expected GET"));
                } else if (databaseAvailable(jdbcUrl)) {
                    respond(exchange, 200, Map.of("status", "ok"));
                } else {
                    respond(exchange, 503, Map.of("error", "Database unavailable"));
                }
            }
        });
        server.start();
        return server;
    }

    private static boolean databaseAvailable(String jdbcUrl) {
        try (var connection = DriverManager.getConnection(jdbcUrl)) {
            return connection.isValid(2);
        } catch (SQLException e) {
            System.err.println("Database check failed, SQLState=" + e.getSQLState());
            return false;
        }
    }

    private static void respond(HttpExchange exchange, int status, Map<String, String> body)
            throws IOException {
        byte[] bytes = JSON.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }
}
