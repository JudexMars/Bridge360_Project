package bridge360;

import bridge360.adapter.http.HiringController;
import bridge360.adapter.http.Router;
import bridge360.adapter.http.WorkspaceHandler;
import bridge360.adapter.jdbc.Database;
import bridge360.application.HiringApplication;
import bridge360.domain.matching.RuleBasedCandidateMatcher;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Bridge360Server {
    private Bridge360Server() {}

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("BRIDGE360_PORT", "8080"));
        var server = start(port, "jdbc:h2:file:./data/bridge360");
        Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(1)));
        System.out.println("http://127.0.0.1:" + server.port() + "/ui/");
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
        boolean started = false;
        try {
            // If H2 is temporarily unavailable, /health will retry.
            database.isReady();
            var router = new Router(new HiringApplication(database, new RuleBasedCandidateMatcher()));
            HiringController.register(router);
            server.createContext("/", router);
            server.createContext("/ui/", new WorkspaceHandler());
            server.setExecutor(workers);
            server.start();
            started = true;
            return running;
        } finally {
            if (!started) {
                running.stop(0);
            }
        }
    }
}
