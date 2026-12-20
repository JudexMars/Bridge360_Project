package bridge360.adapter.jdbc;

import bridge360.application.port.Repositories;
import bridge360.application.port.StorageException;
import bridge360.application.port.Transactions;

import org.h2.jdbcx.JdbcConnectionPool;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.function.Function;

public final class Database implements Transactions, AutoCloseable {
    private static final System.Logger LOG = System.getLogger(Database.class.getName());
    private final JdbcConnectionPool pool;
    private boolean initialized;

    public Database(String url) {
        pool = JdbcConnectionPool.create(url, "", "");
    }

    @Override
    public void close() {
        pool.dispose();
    }

    @Override
    public <T> T execute(Function<Repositories, T> operation) {
        try {
            return transaction(connection -> {
                var db = new Jdbc(connection);
                return operation.apply(new Repositories(
                        new JdbcVacancyRepository(db), new JdbcCandidateRepository(db),
                        new JdbcApplicationRepository(db), new JdbcRelocationRepository(db),
                        new JdbcAnalyticsRepository(db)));
            });
        } catch (SQLException failure) {
            throw new StorageException(failure);
        }
    }

    @Override
    public boolean isReady() {
        try {
            return transaction(connection -> connection.isValid(2));
        } catch (SQLException e) {
            LOG.log(System.Logger.Level.WARNING, "Database check failed, SQLState={0}", e.getSQLState());
            return false;
        }
    }

    @FunctionalInterface
    interface Work<T> {
        T run(Connection connection) throws SQLException;
    }

    <T> T transaction(Work<T> work) throws SQLException {
        try (Connection connection = pool.getConnection()) {
            initialize(connection);
            connection.setAutoCommit(false);
            return runAndCommit(connection, work);
        }
    }

    private static <T> T runAndCommit(Connection connection, Work<T> work) throws SQLException {
        try {
            T result = work.run(connection);
            connection.commit();
            return result;
        } catch (SQLException | RuntimeException | Error failure) {
            rollback(connection, failure);
            throw failure;
        }
    }

    private static void rollback(Connection connection, Throwable failure) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            failure.addSuppressed(rollbackFailure);
        }
    }

    // H2 DDL implicitly commits. Run it before any application transaction.
    private synchronized void initialize(Connection connection) throws SQLException {
        if (initialized) {
            return;
        }
        try (var sql = connection.createStatement()) {
            sql.execute("RUNSCRIPT FROM 'classpath:db/schema.sql' CHARSET 'UTF-8'");
            migrateSalaryColumn(connection, "VACANCIES", "SALARY_BUDGET_MAX");
            migrateSalaryColumn(connection, "CANDIDATES", "SALARY_EXPECTATION");
            initialized = true;
        }
    }

    // Older files stored DECIMAL(19,2). Inspect each column separately so a restart
    // between the two DDL commits resumes the upgrade without rewriting the first table.
    private static void migrateSalaryColumn(Connection connection, String table, String column) throws SQLException {
        try (var query = connection.prepareStatement("""
                SELECT DATA_TYPE FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_SCHEMA = CURRENT_SCHEMA AND TABLE_NAME = ? AND COLUMN_NAME = ?
                """)) {
            query.setString(1, table);
            query.setString(2, column);
            try (var rows = query.executeQuery()) {
                if (!rows.next() || !"NUMERIC".equals(rows.getString(1))) {
                    return;
                }
            }
        }
        try (var sql = connection.createStatement()) {
            sql.execute("ALTER TABLE " + table + " ALTER COLUMN " + column + " SET DATA TYPE DECFLOAT(1000)");
        }
    }
}
