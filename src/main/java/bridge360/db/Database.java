package bridge360.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class Database {
    private final String url;
    private boolean initialized;

    public Database(String url) {
        this.url = url;
    }

    public boolean isReady() {
        try {
            return transaction(connection -> connection.isValid(2));
        } catch (SQLException e) {
            System.err.println("Database check failed, SQLState=" + e.getSQLState());
            return false;
        }
    }

    @FunctionalInterface
    public interface Work<T> {
        T run(Connection connection) throws SQLException;
    }

    public <T> T transaction(Work<T> work) throws SQLException {
        try (Connection connection = DriverManager.getConnection(url)) {
            initialize(connection);
            connection.setAutoCommit(false);
            try {
                T result = work.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException | Error failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
        }
    }

    // H2 DDL implicitly commits. Run it before any application transaction.
    private synchronized void initialize(Connection connection) throws SQLException {
        if (initialized) {
            return;
        }
        try (var sql = connection.createStatement()) {
            sql.execute("RUNSCRIPT FROM 'classpath:db/schema.sql' CHARSET 'UTF-8'");
            initialized = true;
        }
    }
}
