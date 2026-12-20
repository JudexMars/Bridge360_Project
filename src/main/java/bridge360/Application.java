package bridge360;

import bridge360.db.Database;
import bridge360.hiring.HiringApi;
import bridge360.http.Response;
import bridge360.http.Router;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Application {
    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("BRIDGE360_PORT", "8080"));
        var server = start(port, "jdbc:h2:file:./data/bridge360");
        Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(1)));
        System.out.println("http://127.0.0.1:" + server.port() + "/health");
    }

    record Running(HttpServer http, ExecutorService workers, Database database) {
        int port() {
            return http.getAddress().getPort();
        }

        void stop(int delay) {
            http.stop(delay);
            workers.shutdownNow();
            database.close();
        }
    }

    static Running start(int port, String jdbcUrl) throws IOException {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        var database = new Database(jdbcUrl);
        var workers = Executors.newFixedThreadPool(4);
        var running = new Running(server, workers, database);
        try {
            // If H2 is temporarily unavailable, /health will retry.
            database.isReady();
            var router = new Router(database);
            router.add("GET", "/me", (connection, request) -> Response.ok(request.currentUser()));
            HiringApi.register(router);
            server.createContext("/", router);
            server.setExecutor(workers);
            server.start();
            return running;
        } catch (RuntimeException failure) {
            running.stop(0);
            throw failure;
        }
    }
}
